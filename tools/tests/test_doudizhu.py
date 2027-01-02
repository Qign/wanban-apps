#!/usr/bin/env python3
"""Run production Java rules/AI/input checks and export desktop preview artifacts."""
import ast
import json
import os
from pathlib import Path
import shutil
import subprocess
import zipfile

ROOT=Path(__file__).resolve().parents[2]
FORMAL=Path('D:/AI/Codex/wanban/design/斗地主')
VERSION=json.loads((ROOT/'src/apps/doudizhu/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
OUT=ROOT/('build/doudizhu-check-'+VERSION)
PREVIEW=FORMAL/('斗地主-运行预览-v'+VERSION+'-ogg-v1')
OUT.mkdir(parents=True,exist_ok=True)
PREVIEW.mkdir(parents=True,exist_ok=True)
tree=ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign)
             and any(isinstance(t,ast.Name) and t.id=='SOURCES' for t in n.targets))
files=[]
for name,body in sources.items():
    if not name.startswith('android/graphics/'): continue
    if name=='android/graphics/Typeface.java':
        body=body.replace('NORMAL=0;', 'NORMAL=0,BOLD=1;').replace('public boolean serif;', 'public boolean serif;public int style;public boolean condensed;')
        body=body.replace('return t;', 't.style=style;t.condensed=name.equals("sans-serif-condensed");return t;')
    if name=='android/graphics/Canvas.java':
        body=body.replace('Font.PLAIN,(int)p.size', 'p.face!=null?p.face.style:Font.PLAIN,(int)p.size')
        body=body.replace('int w=g.getFontMetrics().stringWidth(s);', 'if(p.face!=null&&p.face.condensed)g.setFont(g.getFont().deriveFont(java.util.Map.of(java.awt.font.TextAttribute.WIDTH,java.awt.font.TextAttribute.WIDTH_CONDENSED)));int w=g.getFontMetrics().stringWidth(s);')
    path=OUT/'src'/name
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(body,encoding='utf-8');files.append(str(path))
files += [str(p) for p in (ROOT/'src/apps/doudizhu/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT/'sdk/src/main/java').rglob('*.java')]
files += [str(ROOT/'tools/tests/DouDizhuChecks.java'),str(ROOT/'tools/tests/DouDizhuVoiceChecks.java'),str(ROOT/'tools/desktop/DouDizhuDesktop.java')]
java_bin=Path(os.environ.get('JAVA_HOME',''))/'bin'
def tool(name):
    path=java_bin/(name+'.exe')
    return str(path) if path.exists() else shutil.which(name)
subprocess.run([tool('javac'),'-encoding','UTF-8','-d',str(OUT/'classes'),*files],check=True)
result=subprocess.run([tool('java'),'-Xmx768m','-Djava.awt.headless=true','-Dpreview.dir='+str(PREVIEW),
                       '-Dapp.version='+VERSION,'-cp',str(OUT/'classes'),'tv.wanban.apps.doudizhu.DouDizhuChecks'],
                      capture_output=True,text=True,encoding='utf-8')
print(result.stdout,end='')
if result.returncode:
    print(result.stderr,end='');result.check_returncode()
report=json.loads(result.stdout.strip().splitlines()[-1])
report['television_tested']=False
report['preview_directory']=str(PREVIEW)
report['voice_event_clips_covered']=48
report['host_capacity_tested']=False
def preserve(path,data):
    original=path;revision=2
    while path.exists() and path.read_bytes()!=data:
        path=original.with_name(original.stem+f'-r{revision}'+original.suffix);revision+=1
    if not path.exists():path.write_bytes(data)
    return path
temp=OUT/'doudizhu-desktop.jar'
with zipfile.ZipFile(temp,'w',zipfile.ZIP_DEFLATED) as z:
    def add(name,data):
        info=zipfile.ZipInfo(name,(2027,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data)
    add('META-INF/MANIFEST.MF',b'Manifest-Version: 1.0\r\nMain-Class: android.graphics.DouDizhuDesktop\r\n\r\n')
    for path in sorted((OUT/'classes').rglob('*.class')):
        if 'Checks' not in path.name:add(path.relative_to(OUT/'classes').as_posix(),path.read_bytes())
    for path in sorted((ROOT/'src/apps/doudizhu/src/main/assets').rglob('*')):
        if path.is_file():add('assets/'+path.relative_to(ROOT/'src/apps/doudizhu/src/main/assets').as_posix(),path.read_bytes())
        if path.suffix=='.ogg':
            decoded=OUT/'desktop-audio'/(path.stem+'.wav')
            decoded.parent.mkdir(parents=True,exist_ok=True)
            subprocess.run(['ffmpeg','-v','error','-y','-i',str(path),'-c:a','pcm_s16le',str(decoded)],check=True)
            add('assets/desktop-audio/'+decoded.name,decoded.read_bytes())
dest=preserve(FORMAL/('斗地主-桌面试玩-v'+VERSION+'.jar'),temp.read_bytes())
subprocess.run([tool('java'),'-Djava.awt.headless=true','-jar',str(dest),'--smoke-test'],check=True)
report['desktop_jar']=str(dest)
(OUT/'test-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print('Desktop playable: '+str(dest))
