"""Archive the verified OGG release and its corresponding sources without overwriting history."""
import hashlib
import io
import json
from pathlib import Path
import zipfile

ROOT=Path(__file__).resolve().parents[1]
FORMAL=Path('D:/AI/Codex/wanban/design/斗地主')

def preserve(path,data):
    if path.exists() and path.read_bytes()!=data:
        raise FileExistsError('Use a new artifact version: '+str(path))
    if not path.exists():path.write_bytes(data)

def main():
    package=json.loads((ROOT/'build/doudizhu-ogg-validation/package-report.json').read_text(encoding='utf-8'))
    tests=json.loads((ROOT/'build/doudizhu-check-0.1.2/test-report.json').read_text(encoding='utf-8'))
    assert tests['assertions']==30566 and package['audio_clips']==48 and package['ogg_decode_verified']
    wba=ROOT/'apps/tv.wanban.doudizhu/0.1.2.wba'
    data=wba.read_bytes();assert hashlib.sha256(data).hexdigest()==package['sha256']
    preserve(FORMAL/'斗地主-小应用包-v0.1.2-OGG-v1.wba',data)
    report=dict(tests=tests,package=package,wav_candidate_bytes=1230056,
                package_reduction_percent=round((1-len(data)/1230056)*100,2),device_tested=False)
    preserve(FORMAL/'斗地主-OGG验证数据-v0.1.2-v1.json',(json.dumps(report,ensure_ascii=False,indent=2)+chr(10)).encode('utf-8'))
    paths=[]
    for sub in ('src/apps/doudizhu','sdk','gradle'):
        paths.extend(p for p in (ROOT/sub).rglob('*') if p.is_file() and 'build' not in p.relative_to(ROOT/sub).parts)
    for name in ('build.gradle.kts','settings.gradle.kts','gradle.properties','gradlew','gradlew.bat',
                 'tools/pack.py','tools/convert_doudizhu_ogg.py','tools/generate_doudizhu_voice.py',
                 'tools/build_doudizhu_review.py','tools/archive_doudizhu_ogg.py','tools/desktop/DouDizhuDesktop.java',
                 'tools/tests/test_doudizhu.py','tools/tests/check_doudizhu_package.py',
                 'tools/tests/DouDizhuChecks.java','tools/tests/DouDizhuVoiceChecks.java',
                 'tools/tests/test_frozenwinter.py','tools/tests/check_memorywarehouse_package.py'):
        paths.append(ROOT/name)
    contents={p.relative_to(ROOT).as_posix():p.read_bytes() for p in paths}
    original=contents['settings.gradle.kts'].decode('utf-8')
    contents['settings-original.gradle.kts']=contents['settings.gradle.kts']
    settings=[line for line in original.splitlines() if not line.strip().startswith('include(')]
    settings+=['include(":sdk")','include(":apps:doudizhu")']
    contents['settings.gradle.kts']=(chr(10).join(settings)+chr(10)).encode('utf-8')
    hashes={name:hashlib.sha256(body).hexdigest() for name,body in contents.items()}
    contents['SOURCE_SHA256.json']=(json.dumps(hashes,ensure_ascii=False,indent=2)+chr(10)).encode('utf-8')
    stream=io.BytesIO()
    with zipfile.ZipFile(stream,'w',zipfile.ZIP_DEFLATED) as z:
        for name,body in sorted(contents.items()):
            info=zipfile.ZipInfo(name,(2027,1,2,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED
            z.writestr(info,body)
    dest=FORMAL/'斗地主-源码与验证工具-v0.1.2-OGG-v1.zip'
    preserve(dest,stream.getvalue())
    with zipfile.ZipFile(dest) as z:
        assert z.testzip() is None
        for name,expected in hashes.items():assert hashlib.sha256(z.read(name)).hexdigest()==expected
    print(json.dumps(dict(package_bytes=len(data),source_files=len(contents),source_archive=str(dest)),ensure_ascii=False))

if __name__=='__main__':main()
