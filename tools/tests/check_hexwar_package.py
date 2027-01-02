"""Read-only package/source/index assertions for HexWar 0.1.1."""
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import struct
import subprocess
import sys
import wave
import zipfile

sys.stdout.reconfigure(encoding='utf-8')
ROOT=Path(__file__).resolve().parents[2]
entry=json.loads((ROOT/'apps/hexwar/manifest.json').read_text(encoding='utf-8'))['items'][0]
package=ROOT/'apps/tv.wanban.hexwar/0.1.1.wba'
data=package.read_bytes()
row=next(x for x in json.loads((ROOT/'index.json').read_text(encoding='utf-8'))['items'] if x['id']==entry['id'])
assert entry['version']=='0.1.1' and entry['category']=='strategy'
assert {k:v for k,v in row.items() if k not in ('file','size','sha256')}==entry
assert row['size']==len(data) and row['sha256']==hashlib.sha256(data).hexdigest()
assert row['file']=='tv.wanban.hexwar/0.1.1.wba'
spec=importlib.util.spec_from_file_location('pack',ROOT/'tools/pack.py')
pack=importlib.util.module_from_spec(spec);spec.loader.exec_module(pack)
with zipfile.ZipFile(io.BytesIO(data)) as z:
    assert json.loads(z.read('manifest.json'))['items'][0]==entry
    names=set(z.namelist())
    assets={p.relative_to(ROOT/'apps/hexwar/src/main/assets').as_posix() for p in (ROOT/'apps/hexwar/src/main/assets').rglob('*') if p.is_file()}
    assert names=={'manifest.json','app.dex'}|{'assets/'+x for x in assets}
    classes=pack.dex_defined_classes(z.read('app.dex'))
    assert 'Ltv/wanban/apps/hexwar/MyGameApp;' in classes
    assert 'Ltv/wanban/apps/hexwar/HexWarEngine;' in classes
    assert 'Ltv/wanban/apps/hexwar/HexWarGame;' in classes
    assert 'Ltv/wanban/apps/hexwar/MyGame;' not in classes
    assert not any(x.startswith('Ltv/wanban/sdk/') for x in classes)
    wavs=[n for n in names if n.endswith('.wav')]
    assert len(wavs)==7
    for name in wavs:
        sound=z.read(name);assert sound==(ROOT/'apps/hexwar/src/main/assets'/name.removeprefix('assets/')).read_bytes()
        assert 0<len(sound)<=256*1024
        with wave.open(io.BytesIO(sound)) as w:
            assert w.getnchannels()==1 and w.getframerate()==22050 and w.getsampwidth()==2
            frames=w.readframes(w.getnframes());assert any(struct.unpack('<'+'h'*(len(frames)//2),frames))
old=ROOT/'apps/tv.wanban.hexwar/0.1.0.wba'
original=subprocess.run(['git','show','HEAD:apps/tv.wanban.hexwar/0.1.0.wba'],cwd=ROOT,capture_output=True,check=True).stdout
assert old.read_bytes()==original,'Published 0.1.0 must remain unchanged'
print(json.dumps({'package_bytes':len(data),'sha256':row['sha256'],'dex_classes':len(classes),'audio_samples':7,'metadata_match':True,'old_package_preserved':True},ensure_ascii=False))
