#!/usr/bin/env python3
"""Verify actual game rules/input and export desktop renders to the formal design folder."""
import ast
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(os.environ.get('MEMORY_CHECK_OUT', str(ROOT / 'build/memorywarehouse-spatial-check-021')))
FORMAL = Path('D:/AI/Codex/wanban/design/记忆仓库')
VERSION = json.loads((ROOT/'src/apps/memorywarehouse/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
PREVIEW = FORMAL / f'记忆仓库-运行预览-v{VERSION}'
OUT.mkdir(parents=True, exist_ok=True)
preview_revision = 2
while PREVIEW.exists():
    PREVIEW = FORMAL / f'记忆仓库-运行预览-v{VERSION}-r{preview_revision}'
    preview_revision += 1
PREVIEW.mkdir(parents=True, exist_ok=False)
tree = ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SOURCES' for t in n.targets))
sources = {k: v for k, v in sources.items() if k.startswith('android/graphics/')}
sources['android/graphics/Paint.java'] = sources['android/graphics/Paint.java'].replace(
    'public Paint(int flags){}', '''public float measureText(String s,int a,int b){
     java.awt.Font f=new java.awt.Font("Microsoft YaHei",java.awt.Font.PLAIN,(int)size);
     return (float)f.getStringBounds(s.substring(a,b),new java.awt.font.FontRenderContext(null,true,true)).getWidth();}
     public Paint(int flags){}''')
files = []
for name, content in sources.items():
    p = OUT/'src'/name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding='utf-8')
    files.append(str(p))
files += [str(p) for p in (ROOT/'src/apps/memorywarehouse/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT/'sdk/src/main/java').rglob('*.java')]
files += [str(ROOT/'tools/tests/MemoryWarehouseChecks.java'), str(ROOT/'tools/tests/SpatialMemoryChecks.java'), str(ROOT/'tools/desktop/MemoryWarehouseDesktop.java')]
java_bin = Path(os.environ.get('JAVA_HOME', ''))/'bin'
def tool(name):
    candidate = java_bin/(name+'.exe')
    return str(candidate) if candidate.exists() else shutil.which(name)
subprocess.run([tool('javac'), '-encoding', 'UTF-8', '-d', str(OUT/'classes'), *files], check=True)
result = subprocess.run([tool('java'), '-Xmx768m', '-Djava.awt.headless=true', '-Dpreview.dir='+str(PREVIEW),
                         '-cp', str(OUT/'classes'), 'tv.wanban.apps.memorywarehouse.MemoryWarehouseChecks'],
                        capture_output=True, text=True, encoding='utf-8')
print(result.stdout, end='')
if result.returncode:
    print(result.stderr, end='')
    result.check_returncode()
report = {'version': VERSION, 'assertions': int(re.search(r'checks passed: (\d+)', result.stdout).group(1)),
          'pattern_rounds':450, 'generated_stories':768, 'idiom_rounds':128,
          'story_render_variants':72, 'shelf_rounds':720, 'route_rounds':720,
          'preview_directory':str(PREVIEW), 'television_tested':False}
(OUT/'test-report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
temp = OUT/'memorywarehouse-desktop.jar'
with zipfile.ZipFile(temp, 'w', zipfile.ZIP_DEFLATED) as z:
    def add(name, data):
        info = zipfile.ZipInfo(name, (2027, 1, 1, 0, 0, 0))
        info.compress_type = zipfile.ZIP_DEFLATED
        z.writestr(info, data)
    add('META-INF/MANIFEST.MF', b'Manifest-Version: 1.0\r\nMain-Class: android.graphics.MemoryWarehouseDesktop\r\n\r\n')
    for p in sorted((OUT/'classes').rglob('*.class')):
        if 'Checks' not in p.name: add(p.relative_to(OUT/'classes').as_posix(), p.read_bytes())
dest = FORMAL/f'记忆仓库-桌面试玩-v{VERSION}.jar'
data=temp.read_bytes()
revision=2
while dest.exists() and dest.read_bytes()!=data:
    dest=FORMAL/f'记忆仓库-桌面试玩-v{VERSION}-r{revision}.jar'
    revision+=1
if not dest.exists(): dest.write_bytes(data)
subprocess.run([tool('java'), '-Djava.awt.headless=true', '-jar', str(dest), '--smoke-test'], check=True)
report['desktop_jar']=str(dest)
(OUT/'test-report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
print('Desktop playable: '+str(dest))
