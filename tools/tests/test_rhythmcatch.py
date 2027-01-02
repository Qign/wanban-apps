#!/usr/bin/env python3
"""Run production Rhythm Catch on test-only Java2D adapters; validate H5 sound bank."""
import ast
from array import array
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import wave

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/rhythmcatch-check-012'
PREVIEW = Path('D:/AI/Codex/wanban/design/节奏接物/节奏接物-运行预览-v0.1.2')
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW.mkdir(parents=True, exist_ok=True)

tree = ast.parse((ROOT / 'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SOURCES' for t in n.targets))
sources = {k: v for k, v in sources.items() if k.startswith('android/graphics/')}
sources['android/graphics/Shader.java'] = sources['android/graphics/Shader.java'].replace(
    'public enum TileMode', 'public static int creations; public Shader(){creations++;} public enum TileMode')
sources['android/graphics/Path.java'] = sources['android/graphics/Path.java'].replace(
    'final java.awt.geom', 'public static int creations;public Path(){creations++;} final java.awt.geom')
sources['android/graphics/Typeface.java'] = '''package android.graphics;public class Typeface {
public static final int NORMAL=0,BOLD=1;public static final Typeface DEFAULT_BOLD=create("sans",BOLD);
public boolean serif,bold;public static Typeface create(String n,int s){Typeface t=new Typeface();
t.serif=n.equals("serif");t.bold=s==BOLD;return t;}}'''
sources['android/graphics/Paint.java'] = sources['android/graphics/Paint.java'].replace(
    'public enum Style', '''public static class FontMetrics {public float ascent,descent;}
 public float getFontMetrics(FontMetrics f){f.ascent=-size*.8f;f.descent=size*.2f;return size;}
 public FontMetrics getFontMetrics(){FontMetrics f=new FontMetrics();getFontMetrics(f);return f;}
 public void setAlpha(int a){color=(color&0xffffff)|(Math.max(0,Math.min(255,a))<<24);}
 public enum Cap {ROUND,BUTT} public enum Join {ROUND,MITER}
 public void setStrokeCap(Cap c){}public void setStrokeJoin(Join j){}
 public void setPathEffect(DashPathEffect p){}public enum Style''')
sources['android/graphics/DashPathEffect.java'] = '''package android.graphics;
public class DashPathEffect {public DashPathEffect(float[] d,float p){}}'''
sources['android/graphics/Color.java'] = '''package android.graphics;public final class Color {
 public static final int WHITE=-1;public static int argb(int a,int r,int g,int b){return a<<24|r<<16|g<<8|b;}
 public static int rgb(int r,int g,int b){return argb(255,r,g,b);}public static int red(int c){return c>>16&255;}
 public static int green(int c){return c>>8&255;}public static int blue(int c){return c&255;}}'''
sources['android/graphics/RadialGradient.java'] = '''package android.graphics;
public class RadialGradient extends Shader {public RadialGradient(float x,float y,float r,int[] cs,float[] stops,TileMode mode){
java.awt.Color[] colors=new java.awt.Color[cs.length];for(int i=0;i<cs.length;i++)colors[i]=new java.awt.Color(cs[i],true);
value=new java.awt.RadialGradientPaint(x,y,r,stops,colors);}}'''
canvas = sources['android/graphics/Canvas.java'].replace('public final class Canvas {',
    'public final class Canvas { public static boolean raster=false;')
canvas = canvas.replace('new Color(', 'new java.awt.Color(')
canvas = canvas.replace('g.setColor(new java.awt.Color(color,true));g.fillRect(0,0,1280,720);',
    '''java.awt.geom.AffineTransform old=g.getTransform();java.awt.Composite composite=g.getComposite();
    g.setTransform(new java.awt.geom.AffineTransform());g.setComposite(java.awt.AlphaComposite.SrcOver);
    g.setColor(new java.awt.Color(color,true));g.fillRect(0,0,image.getWidth(),image.getHeight());
    g.setTransform(old);g.setComposite(composite);''')
canvas = canvas.replace('Font.PLAIN,(int)p.size', 'p.face!=null&&p.face.bold?Font.BOLD:Font.PLAIN,(int)p.size')
canvas = canvas.replace(' public void drawColor(', ''' public void translate(float x,float y){if(!raster)return;g.translate(x,y);}
 public void drawArc(RectF r,float start,float sweep,boolean center,Paint p){if(!raster)return;
 shape(new Arc2D.Float(r.l,r.t,r.r-r.l,r.b-r.t,-start,-sweep,center?Arc2D.PIE:Arc2D.OPEN),p);}
 public void drawColor(''')
# Stubs use world coordinates before Canvas transforms; check the actual output bounds.
canvas = canvas.replace('if(left<0||left+w>1280||y>720)', '''java.awt.geom.Point2D a=g.getTransform().transform(new Point2D.Float(left,y),null);
  java.awt.geom.Point2D b=g.getTransform().transform(new Point2D.Float(left+w,y),null);
  if(a.getX()<-2||b.getX()>1282||a.getY()>722)''')
canvas = re.sub(r'(public void (?:save\(\)|restore\(\)|clipRect\([^)]*\)|scale\([^)]*\)|concat\([^)]*\)|draw\w+\([^)]*\))\s*\{)',
                r'\1if(!raster)return;', canvas)
sources['android/graphics/Canvas.java'] = canvas
sources['android/view/KeyEvent.java'] = '''package android.view;public final class KeyEvent {
public static final int KEYCODE_DPAD_UP=19,KEYCODE_DPAD_DOWN=20,KEYCODE_DPAD_LEFT=21,KEYCODE_DPAD_RIGHT=22,
KEYCODE_DPAD_CENTER=23,KEYCODE_ENTER=66,KEYCODE_BACK=4,KEYCODE_BUTTON_A=96;}'''
sdk = ROOT / 'sdk/src/main/java'
for path in sdk.rglob('*.java'):
    sources[path.relative_to(sdk).as_posix()] = path.read_text(encoding='utf-8')
previous = subprocess.check_output(['git', '-C', str(ROOT), 'show',
    'fc131aec52d18e27b7b4d073035a9708ccbb0eab:apps/rhythmcatch/src/main/java/tv/wanban/apps/rhythmcatch/RhythmCatchApp.java'], text=True, encoding='utf-8')
sources['tv/wanban/apps/rhythmcatch/PreviousRhythmCatchApp.java'] = previous.replace('RhythmCatchApp', 'PreviousRhythmCatchApp')
files = []
for name, content in sources.items():
    path = OUT / 'src' / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding='utf-8')
    files.append(str(path))
files += [str(p) for p in (ROOT / 'src/apps/rhythmcatch/src/main/java').rglob('*.java')]
files += [str(ROOT / 'tools/tests/RhythmCatchChecks.java')]
java_bin = Path(os.environ.get('JAVA_HOME', '')) / 'bin'
def tool(name):
    exe = java_bin / (name + '.exe')
    return str(exe) if exe.exists() else shutil.which(name)
subprocess.run([tool('javac'), '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
result = subprocess.run([tool('java'), '-Djava.awt.headless=true', '-Dpreview.dir=' + str(PREVIEW),
                         '-cp', str(OUT / 'classes'), 'tv.wanban.apps.rhythmcatch.RhythmCatchChecks'],
                        text=True, encoding='utf-8', capture_output=True)
print(result.stdout, end=''); print(result.stderr, end=''); result.check_returncode()

metadata = json.loads((ROOT / 'src/apps/rhythmcatch/audio-source.json').read_text(encoding='utf-8'))
audio_dir = ROOT / 'src/apps/rhythmcatch/src/main/assets/audio'
assert len(metadata['samples']) == 26
assert len(list(audio_dir.glob('*.wav'))) == 26
h5 = Path('D:/AI/wanban-tv/app/src/main/assets/webgame/rhythm_tv.html').read_bytes()
assert hashlib.sha256(h5).hexdigest() == metadata['sourceSha256']
literal_calls = {(float(f), float(d), k, float(v), float(s) if s else None) for f, d, k, v, s in
    re.findall(r"playTone\(([\d.]+), ([\d.]+), '([a-z]+)', ([\d.]+)(?:, ([\d.]+))?\)", h5.decode('utf-8'))}
for name, row in metadata['samples'].items():
    data = (audio_dir / name).read_bytes()
    assert len(data) == row['bytes'] < 256 * 1024
    assert hashlib.sha256(data).hexdigest() == row['sha256']
    for t in row['tones']:
        if not name.startswith('catch-'):
            assert (t['frequency'], t['duration'], t['waveform'], t['volume'], t['slideTo']) in literal_calls
    with wave.open(str(audio_dir / name)) as wav:
        assert wav.getnchannels() == 1 and wav.getsampwidth() == 2 and wav.getframerate() == 32000
        assert abs(wav.getnframes() / 32000 - max(t['offset'] + t['duration'] for t in row['tones']) - .03) < 1 / 32000 + 1e-6
        values = array('h', wav.readframes(wav.getnframes()))
        assert 0 < max(abs(v) for v in values) < 32767
for i in range(12):
    assert abs(metadata['samples'][f'catch-{i:02d}.wav']['tones'][0]['frequency'] - 440 * 2 ** (i / 12)) < 1e-8
report = dict(version='0.1.2', stdout=result.stdout, audioSamples=26,
              audioPcmBytes=sum(r['bytes'] for r in metadata['samples'].values()),
              androidHardwareTested=False, hostPackagePublished=False)
(OUT / 'test-report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2) + chr(10), encoding='utf-8')
print('26 PCM assets: H5 parameters, 12 catch pitches, cue offsets, sizes, hashes and headroom verified')
