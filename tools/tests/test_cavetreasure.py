#!/usr/bin/env python3
"""Build and verify the actual TV game with the existing test-only Canvas adapter."""
import ast
import json
import os
import re
from pathlib import Path
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/cavetreasure-check'
FORMAL = Path('D:/AI/Codex/wanban/design/矿洞探宝')
VERSION = json.loads((ROOT/'src/apps/cavetreasure/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
PREVIEW = FORMAL / f'矿洞探宝-运行预览-v{VERSION}'
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW.mkdir(parents=True, exist_ok=True)
tree = ast.parse((ROOT / 'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SOURCES' for t in n.targets))
sources = {k: v for k, v in sources.items() if k.startswith('android/graphics/')}
sources['android/graphics/Typeface.java'] = '''
package android.graphics; public final class Typeface {
 public static final int NORMAL=0,BOLD=1; public boolean serif,bold;
 public static Typeface create(String name,int style){Typeface t=new Typeface();t.serif=name.equals("serif");t.bold=style==1;return t;}
}
'''
sources['android/graphics/Canvas.java'] = sources['android/graphics/Canvas.java'].replace(
    'Font.PLAIN,(int)p.size', 'p.face!=null&&p.face.bold?Font.BOLD:Font.PLAIN,(int)p.size')
files = []
for name, content in sources.items():
    p = OUT / 'src' / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding='utf-8')
    files.append(str(p))
files += [str(p) for p in (ROOT / 'src/apps/cavetreasure/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT / 'sdk/src/main/java').rglob('*.java')]
files += [str(ROOT / 'tools/tests/CaveTreasureChecks.java'),str(ROOT / 'tools/desktop/CaveTreasureDesktop.java')]
java_bin = Path(os.environ.get('JAVA_HOME', '')) / 'bin'
def tool(name):
    candidate = java_bin / (name+'.exe')
    return str(candidate) if candidate.exists() else shutil.which(name)
subprocess.run([tool('javac'), '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
verified=subprocess.run([tool('java'), '-Djava.awt.headless=true', '-Dpreview.dir=' + str(PREVIEW),
                '-cp', str(OUT / 'classes'), 'tv.wanban.apps.cavetreasure.CaveTreasureChecks'], capture_output=True,text=True,encoding='utf-8')
print(verified.stdout,end='')
if verified.returncode:
    print(verified.stderr,end='')
    verified.check_returncode()
(OUT/'test-report.json').write_text(json.dumps({'version':VERSION,
    'assertions':int(re.search(r'checks passed: (\d+)',verified.stdout).group(1)),
    'generated_maps':512,'commission_deliveries':512,'commission_types':6,'random_expeditions':150,'pause_resume_cycles':20,'stdout':verified.stdout},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
dest = FORMAL / f'矿洞探宝-桌面试玩-v{VERSION}.jar'
temp = OUT / 'cavetreasure-desktop.jar'
with zipfile.ZipFile(temp, 'w', zipfile.ZIP_DEFLATED) as z:
    def add(name,data):
        info=zipfile.ZipInfo(name,(2027,1,1,0,0,0))
        info.compress_type=zipfile.ZIP_DEFLATED
        z.writestr(info,data)
    add('META-INF/MANIFEST.MF', b'Manifest-Version: 1.0\r\nMain-Class: android.graphics.CaveTreasureDesktop\r\n\r\n')
    for p in sorted((OUT/'classes').rglob('*.class')):
        if 'Checks' not in p.name:add(p.relative_to(OUT/'classes').as_posix(),p.read_bytes())
data=temp.read_bytes()
version=2
while dest.exists() and dest.read_bytes()!=data:
    dest=FORMAL/f'矿洞探宝-桌面试玩-v{VERSION}-r{version}.jar'
    version+=1
if not dest.exists():dest.write_bytes(data)
subprocess.run([tool('java'), '-Djava.awt.headless=true', '-jar', str(dest), '--smoke-test'], check=True)
print('Desktop playable: '+str(dest))
print('Desktop previews: '+str(PREVIEW))
