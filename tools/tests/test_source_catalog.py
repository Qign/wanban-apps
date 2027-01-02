"""Offline migration safety and legacy URL consistency checks."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import source_catalog as sources


class SourceCatalogTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='wanban-sources-')
        self.addCleanup(self.temp.cleanup)
        self.repo = Path(self.temp.name)
        for relative in sources.MAPPINGS:
            self.put(relative, b'#EXTM3U\n# fixture\n' if relative.endswith('.m3u') else b'{"version":2,"items":[]}\n')
        self.put('sources/music/shelves/index.json', json.dumps({'shelves': [{'shelf': '中文'}]}, ensure_ascii=False).encode())
        self.put('sources/music/shelves/中文.json', b'{"stations":[]}\n')

    def put(self, relative, payload):
        path = self.repo / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(payload)

    def test_exact_copy_and_idempotence(self):
        self.assertEqual(len(sources.MAPPINGS) + 2, len(sources.sync(self.repo)))
        for source, target in sources.pairs(self.repo):
            self.assertEqual(source.read_bytes(), target.read_bytes())
        self.assertEqual([], sources.sync(self.repo))

    def test_drift_check_is_read_only_and_cli_fails(self):
        sources.sync(self.repo)
        self.put('index.json', b'{"items":["legacy-only-edit"]}')
        before = (self.repo / 'index.json').read_bytes()
        self.assertEqual(['index.json'], sources.sync(self.repo, check=True))
        result = subprocess.run([sys.executable, sources.__file__, '--repo', str(self.repo), '--check'], capture_output=True)
        self.assertEqual(1, result.returncode)
        self.assertEqual(before, (self.repo / 'index.json').read_bytes())
        sources.sync(self.repo)
        self.assertEqual([], sources.sync(self.repo, check=True))

    def test_missing_source_never_promotes_legacy_or_writes_partial_outputs(self):
        sources.sync(self.repo)
        self.put('sources/apps/index.json', b'{"items":["new"]}')
        before = (self.repo / 'index.json').read_bytes()
        (self.repo / 'sources/plugins/index.json').unlink()
        with self.assertRaises(FileNotFoundError):
            sources.sync(self.repo)
        self.assertEqual(before, (self.repo / 'index.json').read_bytes())

    def test_malformed_json_and_m3u_leave_outlets_intact(self):
        sources.sync(self.repo)
        for relative, invalid in [('sources/apps/index.json', b'{'), ('sources/live/webview.m3u', b'bad')]:
            old = (self.repo / relative).read_bytes()
            target = self.repo / sources.MAPPINGS[relative]
            before = target.read_bytes()
            self.put(relative, invalid)
            with self.assertRaises(ValueError):
                sources.sync(self.repo)
            self.assertEqual(before, target.read_bytes())
            self.put(relative, old)

    def test_shelf_traversal_and_unindexed_files_are_rejected(self):
        for name in ['../escape', 'a/b', 'a' + chr(92) + 'b', 'C:escape', 'index']:
            self.put('sources/music/shelves/index.json', json.dumps({'shelves': [{'shelf': name}]}).encode())
            with self.subTest(name=name), self.assertRaises(ValueError):
                sources.sync(self.repo)
        self.put('sources/music/shelves/index.json', b'{"shelves":[]}')
        with self.assertRaisesRegex(ValueError, 'file set differ'):
            sources.sync(self.repo)

    def test_removed_shelf_legacy_output_is_preserved(self):
        sources.sync(self.repo)
        old = (self.repo / 'music/shelves/中文.json').read_bytes()
        self.put('sources/music/shelves/index.json', b'{"shelves":[]}')
        (self.repo / 'sources/music/shelves/中文.json').unlink()
        sources.sync(self.repo)
        self.assertEqual(old, (self.repo / 'music/shelves/中文.json').read_bytes())

    def test_partial_stage_only_needs_selected_source(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            path = root / sources.APP_INDEX
            path.parent.mkdir(parents=True)
            path.write_bytes(b'{"version":2,"items":[]}')
            self.assertEqual(['index.json'], sources.sync(root, only=[sources.APP_INDEX]))
            self.assertEqual([], sources.sync(root, only=[sources.APP_INDEX], check=True))
        with self.assertRaises(ValueError):
            sources.sync(self.repo, only=['../unknown'])

    def test_etching_runtime_url_is_generated_from_moved_asset(self):
        payload = b'{"version":1,"templates":[]}'
        self.put(sources.ETCHING_LIBRARY, payload)
        changed = sources.sync(self.repo, only=[sources.ETCHING_LIBRARY])
        self.assertEqual(['apps/etching/src/main/assets/templates-v1.json'], changed)
        self.assertEqual(payload, (self.repo / changed[0]).read_bytes())
        self.assertEqual([], sources.sync(self.repo, only=[sources.ETCHING_LIBRARY], check=True))

    def test_music_refresh_selection_does_not_touch_other_outlets(self):
        sources.sync(self.repo)
        self.put('index.json', b'keep unrelated draft')
        self.put('sources/music/shelves/中文.json', b'{"stations":["changed"]}')
        self.assertEqual(['music/shelves/中文.json'], sources.sync(self.repo, only=['music']))
        self.assertEqual(b'keep unrelated draft', (self.repo / 'index.json').read_bytes())


if __name__ == '__main__':
    unittest.main()
