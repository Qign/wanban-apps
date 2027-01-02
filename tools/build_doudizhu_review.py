#!/usr/bin/env python3
"""Package an already-built official app for local review; never edit the market index."""
import argparse
import hashlib
import importlib.util
import io
import json
import os
from pathlib import Path
import subprocess
import shutil
import zipfile
import wave

ROOT=Path(__file__).resolve().parents[1]
FORMAL=Path('D:/AI/Codex/wanban/design/斗地主')
VERSION=json.loads((ROOT/'src/apps/doudizhu/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
WORK=ROOT/('build/doudizhu-package-'+VERSION)
def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module);return module
pack=load('pack',ROOT/'tools/pack.py')
scanner=load('dex_scan',ROOT/'tools/tests/check_memorywarehouse_package.py')
def preserve(path,data):
    original=path;revision=2
    while path.exists() and path.read_bytes()!=data:
        path=original.with_name(original.stem+f'-r{revision}'+original.suffix);revision+=1
    if not path.exists():path.write_bytes(data)
    return path
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--host-apk',type=Path);args=parser.parse_args()
    WORK.mkdir(parents=True,exist_ok=True);(WORK/'dex').mkdir(exist_ok=True)
    source=pack.load_app_manifest('doudizhu');pack.validate_entry(source,VERSION)
    actual_index=json.loads((ROOT/'sources/apps/index.json').read_text(encoding='utf-8'))
    previous=next((row for row in actual_index['items'] if row.get('id')==source['id']),None)
    expected='0.1.0' if previous is None else '.'.join(previous['version'].split('.')[:2]+[str(int(previous['version'].split('.')[2])+1)])
    assert VERSION==expected, 'Review version must be the next unpublished patch: '+expected
    assert not (ROOT/('apps/'+source['id']+'/'+VERSION+'.wba')).exists(), 'Never overwrite a published version'
    assert source['id']=='tv.wanban.doudizhu'
    assert source['entry']=='tv.wanban.apps.doudizhu.DouDizhuApp'
    assert source['input']['pointer']['mode']=='drag'
    with zipfile.ZipFile(ROOT/'src/apps/doudizhu/build/outputs/aar/doudizhu-release.aar') as z:
        (WORK/'classes.jar').write_bytes(z.read('classes.jar'))
    lock=pack.validate_lock(ROOT)
    sdk_bytes=pack.artifact_path(ROOT).read_bytes()
    assert hashlib.sha256(sdk_bytes).hexdigest()==lock['artifact_sha256']
    (WORK/'sdk-classpath.jar').write_bytes(sdk_bytes)
    env=os.environ.copy();env['PATH']=str(Path(env['JAVA_HOME'])/'bin')+os.pathsep+env['PATH']
    sdk=pack.find_android_sdk()
    subprocess.run([str(pack.find_d8(sdk)),'--release','--lib',str(pack.compile_options(sdk)),
                    '--classpath',str(WORK/'sdk-classpath.jar'),'--min-api','23','--output',str(WORK/'dex'),str(WORK/'classes.jar')],check=True,env=env)
    dex=(WORK/'dex/classes.dex').read_bytes()
    cs,types,methods,fields,_,_=scanner.dex(dex)
    assert 'L'+source['entry'].replace('.','/')+';' in cs
    assert all(n.startswith('Ltv/wanban/apps/doudizhu/') for n in cs),sorted(cs)
    linkage=None
    if args.host_apk:
        host_cs,host_ms,host_fs=set(),set(),set()
        with zipfile.ZipFile(args.host_apk) as z:
            for name in z.namelist():
                if name.startswith('classes') and name.endswith('.dex'):
                    c,_,_,_,m,f=scanner.dex(z.read(name));host_cs.update(c);host_ms.update(m);host_fs.update(f)
        for items,host in [(types,host_cs),(methods,host_ms),(fields,host_fs)]:
            missing={n for n in items if n.startswith('Ltv/wanban/sdk/')}-host
            assert not missing,sorted(missing)
        linkage=str(args.host_apk)
    content=io.BytesIO()
    asset_root=ROOT/'src/apps/doudizhu/src/main/assets'
    assets={('assets/'+p.relative_to(asset_root).as_posix()):p.read_bytes() for p in asset_root.rglob('*') if p.is_file()}
    audio_checker=load('doudizhu_audio_check',ROOT/'tools/tests/check_doudizhu_package.py')
    audio_report=audio_checker.verify_audio(assets)
    with zipfile.ZipFile(content,'w',zipfile.ZIP_DEFLATED) as z:
        pack.zip_add(z,'manifest.json',(json.dumps({'version':2,'items':[source]},ensure_ascii=False,indent=2)+'\n').encode('utf-8'))
        pack.zip_add(z,'app.dex',dex)
        for name,asset_data in sorted(assets.items()):pack.zip_add(z,name,asset_data)
    data=content.getvalue();assert len(data)<8*1024*1024
    dest=preserve(FORMAL/('斗地主-小应用包-v'+VERSION+'.wba'),data)
    with zipfile.ZipFile(dest) as z:
        assert z.testzip() is None and set(z.namelist())=={'manifest.json','app.dex'}|set(assets)
        for name,asset_data in assets.items():assert z.read(name)==asset_data
    # Isolated review catalog: validate all three layers without changing the release channel.
    stage=WORK/'metadata-review'
    (stage/'src/apps/doudizhu').mkdir(parents=True,exist_ok=True)
    (stage/'apps/tv.wanban.doudizhu').mkdir(parents=True,exist_ok=True)
    shutil.copyfile(ROOT/'src/apps/doudizhu/manifest.json',stage/'src/apps/doudizhu/manifest.json')
    shutil.copyfile(dest,stage/('apps/tv.wanban.doudizhu/'+VERSION+'.wba'))
    row=dict(source,file='tv.wanban.doudizhu/'+VERSION+'.wba',size=len(data),sha256=hashlib.sha256(data).hexdigest())
    (stage/'index.json').write_text(json.dumps({'version':2,'base':'apps/','items':[row]},ensure_ascii=False,indent=2),encoding='utf-8')
    checker=Path('D:/Users/Documents/OS/wanban Wiki/Skills/wanban-apps-dev/scripts/check_release_metadata.py')
    check=subprocess.run([os.sys.executable,str(checker),'--repo',str(stage),'--app','doudizhu','--json'],capture_output=True,text=True,encoding='utf-8',env=dict(env,PYTHONIOENCODING='utf-8'),check=True)
    metadata=json.loads(check.stdout)
    assert metadata['checked']==1 and not metadata['errors'] and not metadata['warnings'],metadata
    (WORK/'metadata-report.json').write_text(json.dumps(metadata,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    report={'id':source['id'],'version':VERSION,'package':str(dest),'size':len(data),'sha256':hashlib.sha256(data).hexdigest(),
            'dex_classes':len(cs),'sdk_bundled':False,'market_index_modified':False,'host_sdk_linkage_checked':linkage,'television_tested':False,
            'category':source['category'],'metadata_review_catalog':str(stage),'metadata_errors':metadata['errors'],'metadata_warnings':metadata['warnings']}
    report.update(audio_clips=len(assets),audio_source_hashes_verified=True,host_48_sample_capacity_verified=False)
    report.update(audio_report)
    (WORK/'package-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False,indent=2))
if __name__=='__main__':main()
