"""Validate the release artifact, original packages, and actual host SDK linkage."""
import argparse
import hashlib
import importlib.util
import io
import json
from pathlib import Path
import subprocess
import wave
import zipfile
ROOT=Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('dex_scan',ROOT/'tools/tests/check_memorywarehouse_package.py')
scan=importlib.util.module_from_spec(spec);spec.loader.exec_module(scan)
parser=argparse.ArgumentParser();parser.add_argument('--host-apk',required=True,type=Path)
parser.add_argument('--history-dir',type=Path,help='read-only original WBA folder for an isolated local candidate')
args=parser.parse_args()
source=json.loads((ROOT/'src/apps/kitchenclash/manifest.json').read_text(encoding='utf-8'))['items'][0]
catalog=json.loads((ROOT/'sources/apps/index.json').read_text(encoding='utf-8'))
row=next(r for r in catalog['items'] if r['id']==source['id'])
package=ROOT/'apps'/row['file'];data=package.read_bytes();digest=hashlib.sha256(data).hexdigest()
assert source['version']==row['version']
assert {k:v for k,v in row.items() if k not in ('file','size','sha256')}==source
assert row['size']==len(data) and row['sha256']==digest
names={'pan_throw.wav','plate_break.wav','pan_land.wav','round_end.wav'}
audio=[]
with zipfile.ZipFile(package) as z:
    assert z.testzip() is None
    assert set(z.namelist())=={'manifest.json','app.dex','assets/audio-source.json'}|{'assets/audio/'+n for n in names}
    assert sum(i.file_size for i in z.infolist())<16*1024*1024
    assert json.loads(z.read('manifest.json'))['items'][0]==source
    assert len(json.loads(z.read('assets/audio-source.json'))['files'])==4
    cs,types,methods,fields,_,_=scan.dex(z.read('app.dex'))
    assert all(n.startswith('Ltv/wanban/apps/kitchenclash/') for n in cs),sorted(cs)
    assert not any('Desktop' in n or 'Checks' in n for n in cs)
    assert 'L'+source['entry'].replace('.','/')+';' in cs
    for name in sorted(names):
        raw=z.read('assets/audio/'+name);assert 0<len(raw)<=256*1024
        with wave.open(io.BytesIO(raw)) as w:
            assert w.getsampwidth()==2 and w.getnchannels()==1 and w.getframerate()==22050
            duration=w.getnframes()/w.getframerate();assert 0<duration<1
            pcm=w.readframes(w.getnframes());assert any(pcm)
        audio.append({'file':name,'bytes':len(raw),'seconds':duration})
host_cs,host_ms,host_fs=set(),set(),set()
with zipfile.ZipFile(args.host_apk) as z:
    for name in z.namelist():
        if name.startswith('classes') and name.endswith('.dex'):
            c,_,_,_,m,f=scan.dex(z.read(name));host_cs.update(c);host_ms.update(m);host_fs.update(f)
for refs,defined in [(types,host_cs),(methods,host_ms),(fields,host_fs)]:
    missing={r for r in refs if r.startswith('Ltv/wanban/sdk/')}-defined
    assert not missing,sorted(missing)
old_hashes={}
history=args.history_dir or ROOT/'apps'/source['id']
for original in sorted(history.glob('*.wba')):
    version=original.stem
    if version==source['version']:continue
    rel='apps/'+source['id']+'/'+version+'.wba'
    baseline=original.read_bytes() if args.history_dir else subprocess.check_output(['git','-c','safe.directory='+str(ROOT),'-C',str(ROOT),'show','HEAD:'+rel])
    assert (ROOT/rel).read_bytes()==baseline
    old_hashes[version]=hashlib.sha256(baseline).hexdigest()
assert old_hashes,'expected previous released packages'
report={'version':source['version'],'bytes':len(data),'sha256':digest,'audio':audio,'classes':sorted(cs),
        'sdk_bundled':False,'test_or_desktop_classes_bundled':False,'actual_host_sdk_linkage':str(args.host_apk),
        'old_packages_unchanged':old_hashes,'television_tested':False}
out=ROOT/'build/kitchenclash-check/package-report.json'
out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(json.dumps(report,ensure_ascii=False,indent=2)+chr(10),encoding='utf-8')
print(json.dumps(report,ensure_ascii=False,indent=2))
