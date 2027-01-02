"""Compile production Java, exercise rules/input, and render desktop previews."""
import ast
import json
import os
from pathlib import Path
import subprocess
import sys
import zipfile
sys.stdout.reconfigure(encoding='utf-8')

ROOT=Path(__file__).resolve().parents[2]
OUT=Path(os.environ.get('HEXWAR_CHECK_OUT','D:/AI/Codex/wanban/check/expedition-012-release-tests'))
FORMAL=Path('D:/AI/Codex/wanban/design/六角战棋')
PREVIEW=FORMAL/'远征小队-运行预览-v0.1.2'
PREVIEW.mkdir(parents=True,exist_ok=True)
tree=ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='SOURCES' for t in n.targets))
files=[]
for name,body in sources.items():
    if not name.startswith('android/graphics/'):continue
    if name.endswith('Typeface.java'):
        body=body.replace('public static final int NORMAL=0;', 'public static final int NORMAL=0;public static final Typeface DEFAULT=new Typeface(),DEFAULT_BOLD=new Typeface();')
    if name.endswith('Canvas.java'):
        body=body.replace('public final class Canvas {','public final class Canvas { public java.awt.image.BufferedImage desktopImage(){return image;}')
    path=OUT/'src'/name
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(body,encoding='utf-8');files.append(str(path))
files += [str(p) for p in (ROOT/'src/apps/hexwar/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT/'sdk/src/main/java').rglob('*.java')]
files += [str(ROOT/'tools/tests/HexWarChecks.java'),str(ROOT/'tools/tests/HexWarExpeditionChecks.java')]
desktop=ROOT/'tools/desktop/HexWarDesktop.java'
if desktop.exists():files.append(str(desktop))
jdk=Path(os.environ.get('JAVA_HOME','D:/Developer/DevTools/jdk-17'))/'bin'
subprocess.run([str(jdk/'javac.exe'),'-encoding','UTF-8','-d',str(OUT/'classes'),*files],check=True)
result=subprocess.run([str(jdk/'java.exe'),'-Xmx512m','-Djava.awt.headless=true','-Dpreview.dir='+str(PREVIEW),'-cp',str(OUT/'classes'),'tv.wanban.apps.hexwar.HexWarChecks'],capture_output=True,text=True,encoding='utf-8')
print(result.stdout,end='');print(result.stderr,end='')
result.check_returncode()
report=json.loads(result.stdout.strip().splitlines()[-1])
report['television_tested']=False
noop=OUT/'noop/android/graphics/Canvas.java'
noop.parent.mkdir(parents=True,exist_ok=True)
noop.write_text('''package android.graphics;public final class Canvas {
public static int overflows;public Canvas(){}public void drawColor(int color){}
public void drawPath(Path p,Paint q){}public void drawOval(RectF r,Paint p){}
public void drawRect(float a,float b,float c,float d,Paint p){}
public void drawRoundRect(RectF r,float a,float b,Paint p){}
public void drawLine(float a,float b,float c,float d,Paint p){}
public void drawCircle(float a,float b,float c,Paint p){}
public void drawText(String s,float a,float b,Paint p){}public void save(String s){}
public java.awt.image.BufferedImage desktopImage(){return null;}}
''',encoding='utf-8')
subprocess.run([str(jdk/'javac.exe'),'-cp',str(OUT/'classes'),'-d',str(OUT/'noop-classes'),str(noop)],check=True)
perf=subprocess.run([str(jdk/'java.exe'),'-cp',str(OUT/'noop-classes')+os.pathsep+str(OUT/'classes'),'tv.wanban.apps.hexwar.HexWarChecks','--perf'],capture_output=True,text=True,encoding='utf-8')
print(perf.stdout,end='');print(perf.stderr,end='');perf.check_returncode();report.update(json.loads(perf.stdout.strip().splitlines()[-1]))
(OUT/'test-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
if desktop.exists():
    target=OUT/'hexwar-desktop.jar'
    with zipfile.ZipFile(target,'w',zipfile.ZIP_DEFLATED) as z:
        def add(name,data):
            info=zipfile.ZipInfo(name,(2027,1,2,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data)
        add('META-INF/MANIFEST.MF',b'Manifest-Version: 1.0\r\nMain-Class: android.graphics.HexWarDesktop\r\n\r\n')
        for p in sorted((OUT/'classes').rglob('*.class')):
            if 'Checks' not in p.name:add(p.relative_to(OUT/'classes').as_posix(),p.read_bytes())
        for p in (ROOT/'src/apps/hexwar/src/main/assets').rglob('*'):
            if p.is_file():add('assets/'+p.relative_to(ROOT/'src/apps/hexwar/src/main/assets').as_posix(),p.read_bytes())
    dest=FORMAL/'远征小队-桌面试玩-v0.1.2.jar'
    data=target.read_bytes();revision=2
    while dest.exists() and dest.read_bytes()!=data:
        dest=FORMAL/f'远征小队-桌面试玩-v0.1.2-r{revision}.jar';revision+=1
    if not dest.exists():dest.write_bytes(data)
    subprocess.run([str(jdk/'java.exe'),'-Djava.awt.headless=true','-jar',str(dest),'--smoke-test'],check=True)
    print('Desktop: '+str(dest))
