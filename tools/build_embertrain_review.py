"""Build a review in an isolated repository via the normal packer; never edit the live index."""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import shutil
import subprocess
import zipfile

ROOT=Path(__file__).resolve().parents[1]
FORMAL=Path('D:/AI/Codex/wanban/design/余烬列车')
CHECK=Path('D:/AI/Codex/wanban/check')

def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path)
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module);return module

def main():
    args=argparse.ArgumentParser()
    args.add_argument('--host-apk',type=Path,required=True)
    args.add_argument('--gradle-home',type=Path,default=Path('D:/Developer/DevTools/gradle-cache'))
    options=args.parse_args()
    manifest=json.loads((ROOT/'src/apps/embertrain/manifest.json').read_text(encoding='utf-8'))
    source=manifest['items'][0];version=source['version'];app_id=source['id']
    channel_bytes=(ROOT/'sources/apps/index.json').read_bytes()
    current=next(x for x in json.loads(channel_bytes)['items'] if x['id']==app_id)
    a,b,c=current['version'].split('.');assert version==f'{a}.{b}.{int(c)+1}'
    assert not (ROOT/f'apps/{app_id}/{version}.wba').exists(),'Published packages cannot be replaced'
    historical={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in (ROOT/f'apps/{app_id}').glob('*.wba')}
    revision=1
    while any(p.exists() for p in [CHECK/f'embertrain-{version}-review-r{revision}',FORMAL/f'余烬列车-电视候选-v{version}-r{revision}.wba',FORMAL/f'余烬列车-三站旅程源码-v{version}-r{revision}.zip',FORMAL/f'余烬列车-候选包校验-v{version}-r{revision}.json']):revision+=1
    stage=CHECK/f'embertrain-{version}-review-r{revision}'
    stage.mkdir(parents=True)
    for filename in ['build.gradle.kts','gradle.properties']:
        shutil.copyfile(ROOT/filename,stage/filename)
    settings=(ROOT/'settings.gradle.kts').read_text(encoding='utf-8').split('rootProject.name')[0]
    settings=settings.replace('pluginManagement {','pluginManagement { resolutionStrategy { eachPlugin { if (requested.id.id == "com.android.library") useModule("com.android.tools.build:gradle:8.7.3") } }',1)
    (stage/'settings.gradle.kts').write_text(settings+chr(10).join(['rootProject.name = "EmberTrainReview"','include(":sdk", ":apps:embertrain")','project(":apps:embertrain").projectDir = file("src/apps/embertrain")','']),encoding='utf-8')
    for module in ['sdk','src/apps/embertrain']:
        shutil.copytree(ROOT/module,stage/module,ignore=shutil.ignore_patterns('build','.gradle'))
    (stage/'sources/apps').mkdir(parents=True)
    (stage/'sources/apps/index.json').write_text(json.dumps({'version':2,'repo':'https://raw.githubusercontent.com/Qign/wanban-apps/main/','base':'apps/','items':[current]},ensure_ascii=False,indent=2),encoding='utf-8')
    (stage/'tools').mkdir()
    for tool in ['pack.py', 'source_catalog.py', 'sdk_api.py', 'sdk_artifact.py', 'sdk/SdkArrayValues.java']:
        (stage/'tools'/tool).parent.mkdir(parents=True,exist_ok=True)
        shutil.copyfile(ROOT/'tools'/tool,stage/'tools'/tool)
    env=os.environ.copy();env.setdefault('JAVA_HOME','D:/Developer/DevTools/jdk-17');env.setdefault('ANDROID_HOME','D:/Developer/DevTools/android-sdk')
    env['GRADLE_USER_HOME']=str(options.gradle_home);env['PYTHONIOENCODING']='utf-8';env['PATH']=env['JAVA_HOME']+'/bin'+os.pathsep+env['PATH']
    gradle=Path('D:/Developer/DevTools/gradle-8.9/bin/gradle.bat')
    result=subprocess.run([str(gradle),':apps:embertrain:assembleRelease',':apps:embertrain:lintRelease',':sdk:assembleRelease','-PpythonExecutable='+os.sys.executable,'--offline','--no-daemon','--console=plain'],cwd=stage,env=env,capture_output=True,text=True,encoding='utf-8',errors='replace')
    (stage/'gradle-report.txt').write_text(result.stdout+result.stderr,encoding='utf-8');print(result.stdout);print(result.stderr);result.check_returncode()
    pack=load('ember_pack',stage/'tools/pack.py');os.environ.update({k:env[k] for k in ['JAVA_HOME','ANDROID_HOME','PATH']})
    pack.validate_entry(source,version)
    work=stage/'dex';work.mkdir()
    with zipfile.ZipFile(stage/'src/apps/embertrain/build/outputs/aar/embertrain-release.aar') as z:
        (work/'app.jar').write_bytes(z.read('classes.jar'))
    lock=pack.validate_lock(stage);sdk_bytes=pack.artifact_path(stage).read_bytes()
    assert hashlib.sha256(sdk_bytes).hexdigest()==lock['artifact_sha256']
    (work/'sdk.jar').write_bytes(sdk_bytes)
    subprocess.run([str(pack.find_d8(pack.find_android_sdk())),'--release','--lib',str(pack.compile_options(pack.find_android_sdk())),'--classpath',str(work/'sdk.jar'),'--min-api','26','--output',str(work),str(work/'app.jar')],env=env,check=True)
    # Use pack.py validation, budgets, immutable WBA creation and isolated index update.
    package=pack.build_wba('embertrain',source,work/'classes.dex')
    pack.update_index(source,package,pack.RAW_BASE_DEFAULT,pack.BASE_DEFAULT,pack.PROXY_DEFAULT)
    scanner=load('ember_dex_scan',ROOT/'tools/tests/check_memorywarehouse_package.py')
    dex=(work/'classes.dex').read_bytes();classes,types,methods,fields,_,_=scanner.dex(dex)
    assert 'L'+source['entry'].replace('.','/')+';' in classes
    assert all(n.startswith('Ltv/wanban/apps/embertrain/') for n in classes)
    host_classes,host_methods,host_fields=set(),set(),set()
    with zipfile.ZipFile(options.host_apk) as z:
        for name in z.namelist():
            if name.startswith('classes') and name.endswith('.dex'):
                cs,_,_,_,ms,fs=scanner.dex(z.read(name));host_classes.update(cs);host_methods.update(ms);host_fields.update(fs)
    for refs,host in [(types,host_classes),(methods,host_methods),(fields,host_fields)]:
        assert not ({x for x in refs if x.startswith('Ltv/wanban/sdk/')}-host),'Unresolved host SDK reference'
    checker=Path('D:/Users/Documents/OS/wanban Wiki/Skills/wanban-apps-dev/scripts/check_release_metadata.py')
    result=subprocess.run([os.sys.executable,str(checker),'--repo',str(stage),'--app','embertrain','--json'],env=env,capture_output=True,text=True,encoding='utf-8',check=True)
    metadata=json.loads(result.stdout);assert metadata['checked']==1 and not metadata['errors'] and not metadata['warnings'],metadata
    (stage/'metadata-report.json').write_text(json.dumps(metadata,ensure_ascii=False,indent=2),encoding='utf-8')
    data=package.read_bytes();destination=FORMAL/f'余烬列车-电视候选-v{version}-r{revision}.wba'
    assert not destination.exists();destination.write_bytes(data)
    assert destination.read_bytes()==data
    assert (ROOT/'sources/apps/index.json').read_bytes()==channel_bytes,'Live channel changed during build'
    for name,digest in historical.items():assert hashlib.sha256((ROOT/f'apps/{app_id}'/name).read_bytes()).hexdigest()==digest
    source_archive=FORMAL/f'余烬列车-三站旅程源码-v{version}-r{revision}.zip'
    assert not source_archive.exists()
    with zipfile.ZipFile(source_archive,'w',zipfile.ZIP_DEFLATED) as z:
        for folder in ['sdk','src/apps/embertrain']:
            for path in sorted((stage/folder).rglob('*')):
                if path.is_file() and 'build' not in path.relative_to(stage/folder).parts:z.write(path,path.relative_to(stage).as_posix())
        for filename in ['build.gradle.kts','settings.gradle.kts','gradle.properties']:z.write(stage/filename,filename)
        for filename in ['tools/build_embertrain_review.py','tools/tests/test_embertrain.py','tools/tests/EmberTrainChecks.java','tools/desktop/EmberTrainDesktop.java','tools/tests/test_frozenwinter.py','tools/pack.py','tools/source_catalog.py','tools/sdk_api.py','tools/sdk_artifact.py','tools/sdk/SdkArrayValues.java','tools/tests/check_memorywarehouse_package.py']:z.write(ROOT/filename,filename)
    report={'version':version,'package':str(destination),'bytes':len(data),'sha256':hashlib.sha256(data).hexdigest(),'candidate_repo':str(stage),'source_archive':str(source_archive),'release_and_lint':True,'dex_classes':len(classes),'sdk_bundled':False,'host_linkage':str(options.host_apk),'metadata_errors':metadata['errors'],'metadata_warnings':metadata['warnings'],'live_index_unchanged':True,'historical_packages':historical,'published':False,'television_tested':False}
    report_path=FORMAL/f'余烬列车-候选包校验-v{version}-r{revision}.json';assert not report_path.exists();report_path.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False,indent=2))

if __name__=='__main__':main()
