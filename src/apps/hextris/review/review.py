"""Optional production-app input checks and desktop screenshots; not a WBA builder."""
import ast
import hashlib
import json
from pathlib import Path
import re
import subprocess
import wave

ROOT = Path(__file__).resolve().parents[4]
APP = ROOT / 'src/apps/hextris'
OUT = ROOT / 'build/hextris-review'
FORMAL = Path('D:/AI/Codex/wanban/design/六边消消')
JDK = Path(json.loads((ROOT / 'tools/app.local.json').read_text())['java_home']) / 'bin'
version = json.loads((APP / 'manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
preview = FORMAL / ('六边消消-四项优化-运行预览-v' + version + '-r1')
revision = 1
while preview.exists():
    revision += 1
    preview = FORMAL / ('六边消消-四项优化-运行预览-v' + version + '-r' + str(revision))
preview.mkdir(parents=True)
tree = ast.parse((ROOT / 'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SOURCES' for t in n.targets))
# Add the Android graphics overloads used by this renderer to the shared Java2D adapter.
sources['android/graphics/Canvas.java'] = sources['android/graphics/Canvas.java'].replace(
    ' public void save(){', '''
 public void translate(float x,float y){g.translate(x,y);}
 public void rotate(float a){g.rotate(Math.toRadians(a));}
 public void drawLines(float[] v,int start,int count,Paint p){for(int i=start;i<start+count;i+=4)drawLine(v[i],v[i+1],v[i+2],v[i+3],p);}
 public void drawText(String s,int start,int end,float x,float y,Paint p){drawText(s.substring(start,end),x,y,p);}
 public void save(){''')
sources['android/graphics/Paint.java'] = sources['android/graphics/Paint.java'].replace(
    ' public void setShader', '''
 public void setFakeBoldText(boolean b){}
 public float measureText(String s,int start,int end){return measureText(s.substring(start,end));}
 public float measureText(String s){return (float)new java.awt.Font("Microsoft YaHei",0,(int)size).getStringBounds(s,new java.awt.font.FontRenderContext(null,true,true)).getWidth();}
 public void setShader''')
files = []
for name, body in sources.items():
    if not name.startswith('android/graphics/'):
        continue
    target = OUT / 'src' / name
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(body, encoding='utf-8')
    files.append(str(target))
files += [str(p) for p in (APP / 'src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT / 'sdk/src/main/java').rglob('*.java')]
files.append(str(APP / 'review/HextrisAppChecks.java'))
subprocess.run([str(JDK / 'javac.exe'), '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
subprocess.run([str(JDK / 'java.exe'), '-Dfile.encoding=UTF-8', '-Djava.awt.headless=true',
                '-Dpreview.dir=' + str(preview), '-Dapp.root=' + str(APP),
                '-cp', str(OUT / 'classes'), 'tv.wanban.apps.hextris.HextrisAppChecks'], check=True)
inventory = json.loads((APP / 'audio-source/sfx-v1.json').read_text())
app_java = (APP / 'src/main/java/tv/wanban/apps/hextris/HextrisApp.java').read_text(encoding='utf-8')
references = set(re.findall(r'playAudio\("([^"]+)"\)', app_java))
assert references == {r['file'] for r in inventory['events']}
for row in inventory['events']:
    path = APP / 'src/main/assets/audio' / row['file']
    assert hashlib.sha256(path.read_bytes()).hexdigest() == row['sha256']
    with wave.open(str(path)) as w:
        assert w.getnchannels() == 1 and w.getsampwidth() == 2 and w.getframerate() == 22050
        assert w.getnframes() * 2 == row['pcmBytes'] < 1000000
        assert w.getnframes() / w.getframerate() < 0.3
print('Seven original WAV effects: event mapping, decoding, hash and PCM budgets passed')
print('Desktop simulations (not device screenshots): ' + str(preview))
