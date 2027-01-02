"""Read-only candidate package/source/index checks; never changes published bundles."""
from pathlib import Path
import hashlib, importlib.util, io, json, wave, zipfile
ROOT=Path(__file__).resolve().parents[2]
entry=json.loads((ROOT/'src/apps/hexwar/manifest.json').read_text(encoding='utf-8'))['items'][0]
version=entry['version'];package=ROOT/f'apps/tv.wanban.hexwar/{version}.wba'
data=package.read_bytes();row=next(x for x in json.loads((ROOT/'sources/apps/index.json').read_text(encoding='utf-8'))['items'] if x['id']==entry['id'])
assert {k:v for k,v in row.items() if k not in ('file','size','sha256')}==entry
assert row['file']==f'tv.wanban.hexwar/{version}.wba' and row['size']==len(data) and row['sha256']==hashlib.sha256(data).hexdigest()
spec=importlib.util.spec_from_file_location('pack',ROOT/'tools/pack.py');pack=importlib.util.module_from_spec(spec);spec.loader.exec_module(pack)
with zipfile.ZipFile(io.BytesIO(data)) as z:
    assert json.loads(z.read('manifest.json'))['items'][0]==entry
    assets=ROOT/'src/apps/hexwar/src/main/assets';names=set(z.namelist())
    assert names=={'manifest.json','app.dex'}|{'assets/'+p.relative_to(assets).as_posix() for p in assets.rglob('*') if p.is_file()}
    classes=pack.dex_defined_classes(z.read('app.dex'))
    assert all('Ltv/wanban/apps/hexwar/'+name+';' in classes for name in ('MyGameApp','HexWarEngine','HexWarGame','HexWarView','HexWarExpedition'))
    assert 'Ltv/wanban/apps/hexwar/MyGame;' not in classes and not any(x.startswith('Ltv/wanban/sdk/') for x in classes)
    wavs=[n for n in names if n.endswith('.wav')];assert len(wavs)==7
    for name in wavs:
        sound=z.read(name);assert sound==(assets/name.removeprefix('assets/')).read_bytes()
        with wave.open(io.BytesIO(sound)) as w:assert w.getnchannels()==1 and w.getframerate()==22050 and w.getsampwidth()==2
published=Path('D:/AI/wanban-apps/apps/tv.wanban.hexwar')
for old in ('0.1.0','0.1.1'):
    assert (ROOT/f'apps/tv.wanban.hexwar/{old}.wba').read_bytes()==(published/f'{old}.wba').read_bytes()
print(json.dumps({'version':version,'package_bytes':len(data),'sha256':row['sha256'],'dex_classes':len(classes),'audio_samples':len(wavs),'metadata_match':True,'published_010_011_preserved':True,'online_verification_required':True},ensure_ascii=False))
