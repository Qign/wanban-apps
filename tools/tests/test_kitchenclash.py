"""Compile real app with desktop graphics adapter; check rules, inputs, and previews."""
import ast
import json
import os
from pathlib import Path
import subprocess
import zipfile
ROOT=Path(__file__).resolve().parents[2]
OUT=Path(os.environ.get('KITCHEN_CHECK_OUT',str(ROOT/'build/kitchenclash-check')))
FORMAL=Path('D:/AI/Codex/wanban/design/厨房大乱斗')
VERSION=json.loads((ROOT/'src/apps/kitchenclash/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
PREVIEW=FORMAL/('厨房大乱斗-运行预览-v'+VERSION+'-v1')
revision=1
while PREVIEW.exists():
    revision+=1;PREVIEW=FORMAL/('厨房大乱斗-运行预览-v'+VERSION+'-v'+str(revision))
PREVIEW.mkdir(parents=True)
tree=ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='SOURCES' for t in n.targets))
files=[]
for name,body in sources.items():
    if not name.startswith('android/graphics/'):continue
    path=OUT/'src'/name;path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(body,encoding='utf-8');files.append(str(path))
files += [str(p) for p in (ROOT/'src/apps/kitchenclash/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT/'sdk/src/main/java').rglob('*.java')]
files += [str(ROOT/'tools/tests/KitchenClashChecks.java')]
desktop=ROOT/'tools/desktop/KitchenClashDesktop.java'
if desktop.exists():files.append(str(desktop))
subprocess.run(['javac','-encoding','UTF-8','-d',str(OUT/'classes'),*files],check=True)
result=subprocess.run(['java','-Dfile.encoding=UTF-8','-Djava.awt.headless=true','-Dpreview.dir='+str(PREVIEW),'-Dkitchen.version='+VERSION,'-cp',str(OUT/'classes'),'tv.wanban.apps.kitchenclash.KitchenClashChecks'],capture_output=True,text=True,encoding='utf-8')
print(result.stdout);print(result.stderr,end='');result.check_returncode()
(OUT/'test-report.txt').write_text(result.stdout+result.stderr,encoding='utf-8')
if desktop.exists():
    content=OUT/'kitchenclash-desktop.jar'
    with zipfile.ZipFile(content,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('META-INF/MANIFEST.MF','Manifest-Version: 1.0\r\nMain-Class: android.graphics.KitchenClashDesktop\r\n\r\n')
        for path in sorted((OUT/'classes').rglob('*.class')):
            if 'Checks' not in path.name:z.write(path,path.relative_to(OUT/'classes').as_posix())
        for path in sorted((ROOT/'src/apps/kitchenclash/src/main/assets').rglob('*')):
            if path.is_file():z.write(path,'assets/'+path.relative_to(ROOT/'src/apps/kitchenclash/src/main/assets').as_posix())
    dest=FORMAL/('厨房大乱斗-桌面试玩-v'+VERSION+'.jar');data=content.read_bytes();revision=2
    while dest.exists() and dest.read_bytes()!=data:
        dest=FORMAL/('厨房大乱斗-桌面试玩-v'+VERSION+'-r'+str(revision)+'.jar');revision+=1
    if not dest.exists():dest.write_bytes(data)
    subprocess.run(['java','-Djava.awt.headless=true','-jar',str(dest),'--smoke-test'],check=True)
    print('Desktop: '+str(dest))
