"""Offline regressions: real temporary Git remotes, no production publication."""
from contextlib import redirect_stdout
import copy
import io
import json
from pathlib import Path
import shutil
import struct
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import app_pipeline as pipeline
import app_publish as publish
import app_dex
from source_catalog import source_path, sync, APP_INDEX

SOURCE = Path(__file__).resolve().parents[2]


def minimal_dex(descriptor='Ltest/Game;'):
    """Small class-table fixture for pack/linkage parsing, not an executable app."""
    data = bytearray(152)
    data[:8] = b'dex\n035\0'
    struct.pack_into('<II', data, 0x38, 1, 112)
    struct.pack_into('<II', data, 0x40, 1, 116)
    struct.pack_into('<II', data, 0x60, 1, 120)
    struct.pack_into('<I', data, 112, 152)
    data.extend(bytes([len(descriptor)]) + descriptor.encode('ascii') + b'\0')
    return bytes(data)


class AppToolTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='wanban-app-tool-')
        self.root = Path(self.temp.name)
        self.repo = self.root / 'repo'; self.repo.mkdir()
        self.entry = {'id': 'test.game', 'name': 'Fixture', 'kind': 'DEX', 'type': 'game',
                      'version': '0.1.0', 'entry': 'test.Game', 'apiVersion': 1,
                      'category': 'puzzle', 'desc': 'Rules', 'instructions': 'Play',
                      'releaseNotes': 'Fixture', 'icon': 'covers/apps/game/icon.png'}
        for relative, content in {
            'src/apps/game/src/main/java/test/Game.java': 'class Game {}',
            'src/apps/game/build.gradle.kts': 'fixture',
            'covers/apps/game/icon.png': 'fixture image',
            'src/apps/other/source.txt': 'unrelated baseline',
            'sdk/source.txt': 'published SDK',
            'sdk/api/public-v1.json': '{"classes": {}}',
            'build.gradle.kts': 'plugins { id("com.android.library") version "8.7.3" apply false }',
            'gradle.properties': 'org.gradle.jvmargs=-Xmx512m',
            'settings.gradle.kts': 'pluginManagement { repositories { google() } }\nrootProject.name = "Fixture"\ninclude(":sdk", ":apps:game")\n',
            'gradle/wrapper/gradle-wrapper.properties': 'fixture',
            'gradlew': 'fixture', 'gradlew.bat': 'fixture', '.gitignore': 'build/\n__pycache__/\n',
        }.items():
            path = self.repo / relative; path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding='utf-8')
        for relative in pipeline.TOOL_FILES:
            path = self.repo / relative; path.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(SOURCE / relative, path)
        pipeline.write(self.repo / 'src/apps/game/manifest.json', {'version': 2, 'items': [self.entry]})
        pipeline.write(self.repo / 'src/apps/game/dev.json', {'designName': 'Fixture', 'checks': []})
        pipeline.write(source_path(self.repo, 'index.json'), {'version': 2, 'repo': 'https://example.test/', 'base': 'apps/', 'items': []})
        self.pack = pipeline.load_module('fixture_pack', self.repo / 'tools/pack.py')
        dex_path = self.root / 'fixture.dex'; dex_path.write_bytes(minimal_dex())
        package = self.pack.build_wba('game', self.entry, dex_path)
        self.pack.update_index(self.entry, package, 'https://example.test/', 'apps/', '')
        index = pipeline.read(self.repo / 'index.json')
        index['items'].append({'id': 'test.other', 'version': '0.9.0', 'sentinel': 'preserve exactly',
                               'url': 'https://legacy.example.test/other'})
        index['customExtension'] = {'retain': True}
        pipeline.write(source_path(self.repo, 'index.json'), index)
        sync(self.repo, only=[APP_INDEX])
        self.git(self.repo, 'init', '-b', 'main')
        self.git(self.repo, 'config', 'user.name', 'Tool Test')
        self.git(self.repo, 'config', 'user.email', 'tool-test@example.invalid')
        self.git(self.repo, 'add', '.')
        self.git(self.repo, 'commit', '-m', 'baseline')
        self.remote = self.root / 'remote.git'
        self.git(self.root, 'clone', '--bare', str(self.repo), str(self.remote))
        self.git(self.repo, 'remote', 'add', 'origin', str(self.remote))
        self.local = {'design_root': str(self.root / 'design'), 'public_base': 'https://example.test/'}
        (self.root / 'design/Fixture').mkdir(parents=True)
        self.original_index = (self.repo / 'index.json').read_bytes()
        self.original_package = package.read_bytes()
        self.output = io.StringIO()

    def tearDown(self):
        self.temp.cleanup()

    @staticmethod
    def git(repo, *args):
        return pipeline.command(['git', *args], repo)

    def remote_bytes(self, base, relative):
        # Exercise actual publication commits; stand in only for the public CDN.
        import subprocess
        result = subprocess.run(['git', '--git-dir', str(self.remote), 'show', 'main:' + relative], capture_output=True)
        if result.returncode:
            raise OSError('Not public yet: ' + relative)
        return result.stdout

    def candidate(self, catalog=None):
        state = pipeline.snapshot(self.repo, 'game', self.local, True, catalog_override=catalog)
        stage = Path(state['run']) / 'stage'
        state['steps']['check'] = {'ok': True}
        pack = pipeline.load_module('candidate_fixture_pack', stage / 'tools/pack.py')
        dex_path = Path(state['run']) / 'fixture.dex'; dex_path.write_bytes(minimal_dex())
        package = pack.build_wba('game', state['entry'], dex_path)
        pack.update_index(state['entry'], package, 'https://example.test/', 'apps/', '')
        pipeline.validate_bundle(stage, 'game', package, pack)
        formal = self.root / 'design/Fixture' / ('candidate-' + Path(state['run']).name + '.wba')
        formal.write_bytes(package.read_bytes())
        state.update({'package': str(package), 'formal_package': str(formal),
                      'package_sha256': pipeline.digest(package.read_bytes()), 'package_bytes': package.stat().st_size,
                      'snapshot_hashes': {**pipeline.files(stage, 'src/apps/game'), **pipeline.files(stage, 'sdk')},
                      'candidate_inputs': {p: pipeline.digest(pipeline.inside(stage, p).read_bytes()) for p in state['inputs']}})
        state['steps']['build'] = {'ok': True}
        pipeline.save(state)
        return state

    def do_publish(self, state, **kwargs):
        with redirect_stdout(self.output), patch.object(publish, 'fetch_public', side_effect=self.remote_bytes):
            publish.publish_candidate(state, self.local, 'Fixture release', **kwargs)

    def test_version_uses_channel_not_source_manifest(self):
        entry = dict(self.entry, version='7.9.99')
        pipeline.write(self.repo / 'src/apps/game/manifest.json', {'version': 2, 'items': [entry]})
        state = pipeline.snapshot(self.repo, 'game', self.local, True)
        self.assertEqual('0.1.1', state['entry']['version'])
        self.assertEqual('7.9.99', pipeline.entry_at(self.repo, 'game')['version'])

    def test_shared_text_checkout_line_endings_do_not_block_publication(self):
        for relative in ('sdk/source.txt', 'sdk/api/public-v1.json', 'build.gradle.kts', 'gradle.properties'):
            path = self.repo / relative
            path.write_bytes(path.read_bytes().replace(b'\r\n', b'\n').replace(b'\n', b'\r\n') + b'\r\n')
        # Commit the content first; only checkout newline differences are allowed.
        self.git(self.repo, 'add', 'sdk/source.txt', 'sdk/api/public-v1.json', 'build.gradle.kts', 'gradle.properties')
        self.git(self.repo, 'commit', '-m', 'Shared newline fixture')
        self.git(self.repo, 'push', 'origin', 'main')
        for relative in ('sdk/source.txt', 'sdk/api/public-v1.json', 'build.gradle.kts', 'gradle.properties'):
            path = self.repo / relative
            path.write_bytes(path.read_bytes().replace(b'\r\n', b'\n'))
        state = self.candidate()
        self.do_publish(state)
        self.assertTrue(state['published'])

    def test_snapshot_isolates_other_games_and_keeps_history(self):
        state = self.candidate(); stage = Path(state['run']) / 'stage'
        self.assertFalse((stage / 'src/apps/other').exists())
        self.assertEqual(self.original_index, (self.repo / 'index.json').read_bytes())
        self.assertEqual(self.original_package, (self.repo / 'apps/test.game/0.1.0.wba').read_bytes())
        self.assertIn('include(":sdk", ":apps:game")', (stage / 'settings.gradle.kts').read_text())
        self.assertIn('project(":apps:game").projectDir = file("src/apps/game")',
                      (stage / 'settings.gradle.kts').read_text())
        self.assertTrue((stage / 'covers/apps/game/icon.png').is_file())

    def test_legacy_remote_engineering_directory_requires_migration(self):
        legacy = self.repo / 'apps/game/manifest.json'
        pipeline.write(legacy, {'version': 2, 'items': [self.entry]})
        self.git(self.repo, 'add', 'apps/game/manifest.json')
        self.git(self.repo, 'commit', '-m', 'Old engineering layout fixture')
        self.git(self.repo, 'push', 'origin', 'main')
        baseline = self.remote_bytes('', 'index.json')
        state = self.candidate()
        with self.assertRaisesRegex(ValueError, 'directory migration first'):
            self.do_publish(state)
        self.assertEqual(baseline, self.remote_bytes('', 'index.json'))

    def test_cannot_rebuild_published_version_or_skip_patch(self):
        for version in ('0.1.0', '0.1.2', '1.0.0', '0.1.01'):
            with self.subTest(version=version), self.assertRaises(ValueError):
                pipeline.snapshot(self.repo, 'game', self.local, True, version)

    def test_first_version_and_duplicate_catalog(self):
        self.assertEqual('0.1.0', pipeline.next_version(None))
        with self.assertRaises(ValueError):
            pipeline.catalog_row({'version': 2, 'items': [self.entry, self.entry]}, 'test.game')

    def test_direct_publish_can_follow_remote_when_working_catalog_is_stale(self):
        first = self.candidate(); self.do_publish(first)
        catalog = publish.remote_catalog(self.repo, self.local)
        second = self.candidate(catalog)
        self.assertEqual('0.1.2', second['entry']['version'])
        self.do_publish(second)
        self.assertEqual(self.original_index, (self.repo / 'index.json').read_bytes())
        public = json.loads(self.remote_bytes('', 'index.json'))
        self.assertEqual('0.1.2', pipeline.catalog_row(public, 'test.game')['version'])

    def test_path_escape_is_rejected(self):
        for value in ('../oops', '/absolute', 'D:/absolute', 'apps/../oops', 'apps' + chr(92) + 'oops'):
            with self.subTest(value=value), self.assertRaises(ValueError):
                pipeline.inside(self.repo, value)

    def test_missing_artwork_blocks_checks(self):
        entry = dict(self.entry, cover='missing.png')
        with self.assertRaisesRegex(ValueError, 'Missing cover'):
            pipeline.inspect(self.repo, 'game', entry, self.pack, {})

    def test_missing_metadata_and_audio_reported(self):
        entry = {k: v for k, v in self.entry.items() if k not in ('category', 'instructions', 'releaseNotes')}
        entry['capabilities'] = ['audio']
        warnings = pipeline.inspect(self.repo, 'game', entry, self.pack, {})
        self.assertEqual(4, len(warnings))

    def test_candidate_source_and_shared_resource_tamper_block_publication(self):
        for relative in ('src/apps/game/src/main/java/test/Game.java', 'sdk/source.txt',
                         'covers/apps/game/icon.png', 'build.gradle.kts', 'settings.gradle.kts', 'tools/app_news.py'):
            with self.subTest(relative=relative):
                state = self.candidate(); path = Path(state['run']) / 'stage' / relative
                path.write_text('changed', encoding='utf-8')
                with self.assertRaisesRegex(ValueError, 'snapshot changed'):
                    pipeline.verify_candidate(state)

    def test_added_source_blocks_publication(self):
        state = self.candidate()
        (Path(state['run']) / 'stage/src/apps/game/new.txt').write_text('new')
        with self.assertRaisesRegex(ValueError, 'snapshot changed'):
            pipeline.verify_candidate(state)

    def test_package_and_formal_tamper_block_publication(self):
        for key in ('package', 'formal_package'):
            with self.subTest(key=key):
                state = self.candidate(); Path(state[key]).write_bytes(b'changed')
                with self.assertRaisesRegex(ValueError, 'changed'):
                    pipeline.verify_candidate(state)

    def test_incomplete_build_cannot_publish(self):
        state = self.candidate(); state['steps']['build']['ok'] = False
        with self.assertRaisesRegex(ValueError, 'No successful'):
            self.do_publish(state)

    def test_optional_warnings_need_a_recorded_reason(self):
        state = self.candidate(); state['warnings'] = ['audio.empty']
        with self.assertRaisesRegex(ValueError, 'warning-reason'):
            self.do_publish(state)

    def test_publish_uses_same_wba_preserves_working_index_and_unrelated_changes(self):
        (self.repo / 'src/apps/other/source.txt').write_text('unrelated work in progress')
        self.git(self.repo, 'add', 'src/apps/other/source.txt')
        staged_before = self.git(self.repo, 'diff', '--cached')
        state = self.candidate(); self.do_publish(state)
        self.assertTrue(state['published'])
        self.assertFalse(state['television_tested'])
        self.assertEqual(self.original_index, (self.repo / 'index.json').read_bytes())
        self.assertEqual(staged_before, self.git(self.repo, 'diff', '--cached'))
        self.assertEqual(b'unrelated baseline', self.remote_bytes('', 'src/apps/other/source.txt'))
        self.assertEqual(Path(state['package']).read_bytes(), self.remote_bytes('', 'apps/test.game/0.1.1.wba'))
        index = json.loads(self.remote_bytes('', 'index.json'))
        self.assertEqual('preserve exactly', pipeline.catalog_row(index, 'test.other')['sentinel'])
        self.assertEqual('https://legacy.example.test/other', pipeline.catalog_row(index, 'test.other')['url'])
        self.assertEqual({'retain': True}, index['customExtension'])
        self.assertEqual(self.original_package, self.remote_bytes('', 'apps/test.game/0.1.0.wba'))
        self.assertEqual('0.1.1', json.loads(self.remote_bytes('', 'app-news.json'))['items'][0]['version'])
        self.assertEqual(self.remote_bytes('', 'index.json'), self.remote_bytes('', APP_INDEX))
        self.assertEqual(self.remote_bytes('', 'app-news.json'), self.remote_bytes('', 'sources/apps/news.json'))

    def test_root_only_edit_blocks_snapshot(self):
        (self.repo / 'index.json').write_text('{"version":2,"items":[]}', encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'Catalog outlets differ'):
            pipeline.snapshot(self.repo, 'game', self.local, True)

    def test_public_legacy_drift_blocks_news_until_both_urls_match(self):
        state = self.candidate()
        def stale_legacy(base, relative):
            return b'{"version":2,"items":[]}' if relative == 'index.json' else self.remote_bytes(base, relative)
        with redirect_stdout(self.output), patch.object(publish, 'fetch_public', side_effect=stale_legacy):
            with self.assertRaisesRegex(ValueError, 'Public catalog outlets differ'):
                publish.publish_candidate(state, self.local, 'Fixture release')
        self.assertTrue(state['steps']['push_release']['ok'])
        self.assertNotIn('prepare_news', state['steps'])
        self.do_publish(state)
        self.assertTrue(state['published'])

    def test_public_verification_failure_resumes_without_rebuild_or_new_release(self):
        state = self.candidate()
        with redirect_stdout(self.output), patch.object(publish, 'fetch_public', side_effect=OSError('CDN delayed')):
            with self.assertRaisesRegex(OSError, 'CDN delayed'):
                publish.publish_candidate(state, self.local, 'Fixture release')
        commit = state['release_commit']; payload = Path(state['package']).read_bytes()
        self.assertTrue(state['steps']['push_release']['ok'])
        self.assertFalse(state['steps']['verify_public_package']['ok'])
        restored = pipeline.read(Path(state['run']) / 'state.json')
        self.do_publish(restored)
        self.assertEqual(commit, restored['release_commit'])
        self.assertEqual(payload, Path(restored['package']).read_bytes())
        count = self.git(self.root, '--git-dir', str(self.remote), 'rev-list', '--count', 'main')
        self.assertEqual('3', count)  # baseline, package, news

    def test_lost_push_response_recognizes_remote_commit(self):
        state = self.candidate(); self.do_publish(state)
        commit = state['release_commit']; stamp = state['published_at']
        state['steps']['push_release']['ok'] = False
        state['steps']['push_news']['ok'] = False
        self.do_publish(state)
        self.assertEqual(commit, state['release_commit'])
        self.assertEqual(stamp, state['published_at'])
        self.assertEqual('3', self.git(self.root, '--git-dir', str(self.remote), 'rev-list', '--count', 'main'))

    def test_feed_push_failure_resumes_only_remaining_steps(self):
        state = self.candidate(); original = publish.push_commit
        def fail_news(value, kind):
            if kind == 'news':
                raise OSError('news network failure')
            return original(value, kind)
        with redirect_stdout(self.output), patch.object(publish, 'fetch_public', side_effect=self.remote_bytes), \
                patch.object(publish, 'push_commit', side_effect=fail_news):
            with self.assertRaises(OSError):
                publish.publish_candidate(state, self.local, 'Fixture release')
        stamp = state['published_at']; news_commit = state['news_commit']
        self.do_publish(state)
        self.assertEqual(stamp, state['published_at'])
        self.assertEqual(news_commit, state['news_commit'])

    def test_resume_keeps_warning_reason(self):
        state = self.candidate(); state['warnings'] = ['metadata.releaseNotes']
        self.do_publish(state, warning_reason='Fixture omission accepted for this test')
        self.do_publish(state)
        self.assertEqual('Fixture omission accepted for this test', state['warning_reason'])

    def test_remote_version_advance_does_not_overwrite(self):
        state = self.candidate(); self.do_publish(state)
        other = self.candidate()
        with self.assertRaisesRegex(ValueError, 'Remote version advanced'):
            self.do_publish(other)
        self.assertEqual(Path(state['package']).read_bytes(), self.remote_bytes('', 'apps/test.game/0.1.1.wba'))

    def test_unpublished_sdk_change_blocks_publish(self):
        (self.repo / 'sdk/source.txt').write_text('local unpublished SDK change')
        state = self.candidate()
        with self.assertRaisesRegex(ValueError, 'unpublished shared input'):
            self.do_publish(state)

    def test_failed_prepare_can_retry_without_removing_partial_checkout(self):
        state = self.candidate(); original = publish.git
        fail_once = {'value': True}
        def fail_commit(repo, *args):
            if args[0] == 'commit' and fail_once['value']:
                fail_once['value'] = False
                raise OSError('interrupted preparation')
            return original(repo, *args)
        with patch.object(publish, 'git', side_effect=fail_commit):
            with self.assertRaises(OSError):
                self.do_publish(state)
        self.do_publish(state)
        self.assertTrue((Path(state['run']) / 'publish-r1').is_dir())
        self.assertTrue((Path(state['run']) / 'publish-r2').is_dir())

    def test_summary_cannot_change_during_resume(self):
        state = self.candidate(); self.do_publish(state)
        with self.assertRaisesRegex(ValueError, 'original summary'):
            publish.publish_candidate(state, self.local, 'Different summary')

    def test_dex_scanner_rejects_bad_header_and_missing_host(self):
        with self.assertRaises(ValueError):
            app_dex.dex(b'not dex')
        state = self.candidate(); host = self.root / 'empty.apk'
        import zipfile
        with zipfile.ZipFile(host, 'w'):
            pass
        with self.assertRaisesRegex(ValueError, 'No host DEX'):
            app_dex.check(Path(state['package']), host)

    def test_public_fetch_uses_http_and_quotes_resource_names(self):
        from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
        import threading
        seen = []
        class Handler(BaseHTTPRequestHandler):
            def do_GET(self):
                seen.append((self.path, self.headers.get('Cache-Control')))
                self.send_response(200); self.end_headers(); self.wfile.write(b'public fixture')
            def log_message(self, *args):
                pass
        server = ThreadingHTTPServer(('127.0.0.1', 0), Handler)
        thread = threading.Thread(target=server.serve_forever, daemon=True); thread.start()
        try:
            payload = publish.fetch_public(f'http://127.0.0.1:{server.server_port}/', 'assets/图.png')
            self.assertEqual(b'public fixture', payload)
            self.assertEqual(('/assets/%E5%9B%BE.png', 'no-cache'), seen[0])
        finally:
            server.shutdown(); server.server_close(); thread.join()

    def test_bundle_rejects_native_code_and_asset_differences(self):
        import zipfile
        for name, message in (('assets/native.so', 'Forbidden'), ('assets/extra.txt', 'Asset set')):
            state = self.candidate(); stage = Path(state['run']) / 'stage'
            with zipfile.ZipFile(state['package'], 'a') as bundle:
                bundle.writestr(name, b'forbidden fixture')
            pack = pipeline.load_module('validate_fixture', stage / 'tools/pack.py')
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, message):
                pipeline.validate_bundle(stage, 'game', Path(state['package']), pack)


if __name__ == '__main__':
    unittest.main(verbosity=2)
