"""Validate the actual release WBA, OGG catalog and optional host SDK linkage."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import re
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]

def verify_audio(assets):
    catalog = json.loads((ROOT/'src/apps/doudizhu/voice/voice-lines-ogg-v1.json').read_text(encoding='utf-8'))
    assert len(catalog['lines']) == 48 and len(assets) == 48
    assert set(assets) == {'assets/audio/'+r['file'] for r in catalog['lines']}
    java = (ROOT/'src/apps/doudizhu/src/main/java/tv/wanban/apps/doudizhu/VoiceClips.java').read_text(encoding='utf-8')
    assert re.findall(r'"([^"]+\.ogg)"', java) == [r['file'] for r in catalog['lines']]
    duration_text = java.split('DURATION_MS={',1)[1].split('}',1)[0]
    assert list(map(int,duration_text.split(','))) == [r['duration_ms'] for r in catalog['lines']]
    work = ROOT/'build/doudizhu-ogg-validation'
    work.mkdir(parents=True, exist_ok=True)
    pcm_total = 0
    for row in catalog['lines']:
        data = assets['assets/audio/'+row['file']]
        assert row['file'].endswith('.ogg') and 0 < len(data) <= 256*1024
        assert len(data) == row['bytes'] and hashlib.sha256(data).hexdigest() == row['sha256']
        assert data == (ROOT/'src/apps/doudizhu/src/main/assets/audio'/row['file']).read_bytes()
        clip = work/row['file']; clip.write_bytes(data)
        info = json.loads(subprocess.check_output(['ffprobe','-v','error','-show_entries',
            'stream=codec_name,sample_rate,channels,duration','-of','json',str(clip)]))['streams'][0]
        assert (info['codec_name'],int(info['sample_rate']),info['channels']) == ('vorbis',24000,1)
        assert abs(float(info['duration'])*1000-row['duration_ms']) < 1
        pcm = subprocess.check_output(['ffmpeg','-v','error','-i',str(clip),'-f','s16le',
                                      '-acodec','pcm_s16le','-ar','24000','-ac','1','-'])
        assert len(pcm) == row['decoded_pcm_bytes'] and 0 < len(pcm) <= 1000000
        pcm_total += len(pcm)
    assert pcm_total <= 16*1024*1024
    return dict(audio_clips=48,audio_bytes=sum(len(a) for a in assets.values()),decoded_pcm_bytes=pcm_total,
                audio_catalog_hashes_verified=True,ogg_decode_verified=True)

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--host-apk',type=Path);args=parser.parse_args()
    source=json.loads((ROOT/'src/apps/doudizhu/manifest.json').read_text(encoding='utf-8'))['items'][0]
    row=next(r for r in json.loads((ROOT/'sources/apps/index.json').read_text(encoding='utf-8'))['items'] if r['id']==source['id'])
    package=ROOT/'apps'/row['file']; data=package.read_bytes()
    assert len(data)==row['size'] and hashlib.sha256(data).hexdigest()==row['sha256']
    with zipfile.ZipFile(package) as z:
        assert z.testzip() is None
        assets={n:z.read(n) for n in z.namelist() if n.startswith('assets/')}
        assert len(z.infolist())==50 and set(z.namelist())=={'manifest.json','app.dex'}|set(assets)
        assert sum(i.file_size for i in z.infolist())<=16*1024*1024 and len(data)<=8*1024*1024
        assert json.loads(z.read('manifest.json'))['items'][0]==source
        dex=z.read('app.dex')
    report=verify_audio(assets)
    spec=importlib.util.spec_from_file_location('scanner',ROOT/'tools/tests/check_memorywarehouse_package.py')
    scanner=importlib.util.module_from_spec(spec);spec.loader.exec_module(scanner)
    cs,types,methods,fields,_,_=scanner.dex(dex)
    assert cs and all(c.startswith('Ltv/wanban/apps/doudizhu/') for c in cs)
    assert 'L'+source['entry'].replace('.','/')+';' in cs
    if args.host_apk:
        host_cs,host_ms,host_fs=set(),set(),set()
        with zipfile.ZipFile(args.host_apk) as z:
            for name in z.namelist():
                if name.startswith('classes') and name.endswith('.dex'):
                    c,_,_,_,m,f=scanner.dex(z.read(name));host_cs.update(c);host_ms.update(m);host_fs.update(f)
        for refs,host in [(types,host_cs),(methods,host_ms),(fields,host_fs)]:
            assert not ({r for r in refs if r.startswith('Ltv/wanban/sdk/')}-host)
    report.update(version=source['version'],size=len(data),sha256=row['sha256'],dex_classes=len(cs),
                  sdk_bundled=False,host_sdk_linkage_checked=str(args.host_apk) if args.host_apk else None,
                  device_tested=False)
    (ROOT/'build/doudizhu-ogg-validation/package-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False,indent=2))

if __name__=='__main__':
    main()
