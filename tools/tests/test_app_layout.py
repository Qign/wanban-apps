import json
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app_layout import check


class LayoutTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.entry = {'id': 'test.game', 'icon': 'covers/apps/game/icon.png'}
        self.write('src/apps/game/manifest.json', {'items': [self.entry]})
        self.write('sources/apps/index.json', {'items': [self.entry]})
        self.image = self.root / 'covers/apps/game/icon.png'
        self.image.parent.mkdir(parents=True)
        self.image.write_bytes(b'image')

    def tearDown(self): self.temp.cleanup()

    def write(self, name, value):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(value), encoding='utf-8')

    def test_new_layout_and_original_package_paths_coexist(self):
        path = self.root / 'apps/test.game/0.1.0.wba'
        path.parent.mkdir(parents=True); path.write_bytes(b'historical package')
        self.assertEqual([], check(self.root)['errors'])

    def test_old_engineering_and_image_addresses_are_rejected(self):
        self.write('apps/game/manifest.json', {})
        self.write('sources/apps/index.json', {'items': [{'icon': 'apps/game/artwork/icon.png'}]})
        errors = check(self.root)['errors']
        self.assertEqual(2, len(errors))

    def test_missing_image_and_stale_check_sources_are_rejected(self):
        self.write('src/apps/game/dev.json', {'checks': [{'sources': ['apps/game/src/Game.java']}]})
        self.write('sources/apps/index.json', {'items': [{'cover': 'covers/missing.png'}]})
        self.assertEqual(2, len(check(self.root)['errors']))

    def test_traversal_image_is_rejected(self):
        self.write('sources/apps/index.json', {'items': [{'icon': '../outside.png'}]})
        self.assertTrue(any('Unsafe' in e for e in check(self.root)['errors']))


if __name__ == '__main__': unittest.main()
