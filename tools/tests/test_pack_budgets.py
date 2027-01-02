import importlib.util
from pathlib import Path
import tempfile, unittest, zipfile
from unittest.mock import patch

spec=importlib.util.spec_from_file_location('pack', Path(__file__).resolve().parents[1] / 'pack.py')
pack=importlib.util.module_from_spec(spec);spec.loader.exec_module(pack)

class PackageBudgets(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory(prefix='wanban-pack-budget-')
        self.root=Path(self.temp.name)
        self.entry={'id':'test.game','entry':'test.Game','version':'0.1.0'}
        self.dex=self.root/'app.dex';self.dex.write_bytes(b'dex fixture')
        self.assets=self.root/'apps/game/src/main/assets';self.assets.mkdir(parents=True)
        self.root_patch=patch.object(pack,'ROOT',self.root);self.root_patch.start()
        self.dex_patch=patch.object(pack,'dex_defined_classes',return_value=['Ltest/Game;']);self.dex_patch.start()
    def tearDown(self):
        self.dex_patch.stop();self.root_patch.stop();self.temp.cleanup()
    def build(self): return pack.build_wba('game', self.entry, self.dex)
    def test_512_entries_including_256_audio(self):
        for i in range(510):
            (self.assets/('%03d.wav'%i if i<256 else '%03d.dat'%i)).write_bytes(b'x')
        with zipfile.ZipFile(self.build()) as z: self.assertEqual(512,len(z.infolist()))
    def test_513_entries_rejected_without_output(self):
        for i in range(511): (self.assets/str(i)).write_bytes(b'x')
        with self.assertRaises(SystemExit): self.build()
        self.assertFalse((self.root/'apps/test.game/0.1.0.wba').exists())
    def test_expanded_budget_rejected_even_if_compressible(self):
        (self.assets/'oversize.bin').write_bytes(bytes(pack.MAX_UNPACKED_BYTES))
        with self.assertRaises(SystemExit): self.build()
        self.assertFalse((self.root/'apps/test.game/0.1.0.wba.tmp').exists())
    def test_existing_version_remains_byte_identical(self):
        out=self.build();original=out.read_bytes()
        (self.assets/'new.bin').write_bytes(b'new resource')
        with self.assertRaises(SystemExit): self.build()
        self.assertEqual(original,out.read_bytes())

if __name__=='__main__':unittest.main(verbosity=2)
