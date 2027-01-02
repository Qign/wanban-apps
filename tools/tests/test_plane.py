#!/usr/bin/env python3
"""Actual flight rules, lifecycle/save regressions and desktop Canvas previews.
Uses the committed SDK v1 so unrelated local SDK work is not required.
"""
import ast
import json
import os
from pathlib import Path
import shutil
import subprocess

ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'build/plane-check-022'
PREVIEW=Path('D:/AI/Codex/wanban/design/飞机大战/飞机大战-运行预览-v0.2.2')
OUT.mkdir(parents=True,exist_ok=True)
PREVIEW.mkdir(parents=True,exist_ok=True)
tree=ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='SOURCES' for t in n.targets))
sources={k:v for k,v in sources.items() if k.startswith('android/graphics/')}
sources['android/graphics/Paint.java']=sources['android/graphics/Paint.java'].replace('ANTI_ALIAS_FLAG=1','ANTI_ALIAS_FLAG=1,DITHER_FLAG=2').replace('public enum Style','public enum Cap {ROUND,BUTT} public void setStrokeCap(Cap c){} public enum Style')
sources['android/graphics/Paint.java']=sources['android/graphics/Paint.java'].replace(' public Paint(int flags)', ''' public float measureText(String text){java.awt.Graphics2D g=new java.awt.image.BufferedImage(1,1,2).createGraphics();float result=g.getFontMetrics(new java.awt.Font(face!=null&&face.serif?"SimSun":"Microsoft YaHei",face!=null&&face.bold?java.awt.Font.BOLD:java.awt.Font.PLAIN,(int)size)).stringWidth(text);g.dispose();return result;}
 public Paint(int flags)''')
sources['android/graphics/Typeface.java']='''package android.graphics;public class Typeface {public static final int NORMAL=0,BOLD=1;public boolean serif,bold;public static Typeface create(String n,int s){Typeface t=new Typeface();t.serif=n.equals("serif");t.bold=s==1;return t;}}'''
sources['android/graphics/Canvas.java']=sources['android/graphics/Canvas.java'].replace('Font.PLAIN,(int)p.size','p.face!=null&&p.face.bold?Font.BOLD:Font.PLAIN,(int)p.size').replace(' public void drawColor(',''' public void translate(float x,float y){g.translate(x,y);}
 public void drawRoundRect(float l,float t,float r,float b,float rx,float ry,Paint p){drawRoundRect(new RectF(l,t,r,b),rx,ry,p);}
 public void drawOval(float l,float t,float r,float b,Paint p){drawOval(new RectF(l,t,r,b),p);}
 public void drawLines(float[] a,int offset,int count,Paint p){for(int i=offset;i<offset+count;i+=4)drawLine(a[i],a[i+1],a[i+2],a[i+3],p);}
 public void drawColor(''')
sources['android/graphics/RadialGradient.java']='''package android.graphics;public class RadialGradient extends Shader {public RadialGradient(float x,float y,float r,int[] cs,float[] stops,TileMode mode){java.awt.Color[] colors=new java.awt.Color[cs.length];for(int i=0;i<cs.length;i++)colors[i]=new java.awt.Color(cs[i],true);value=new java.awt.RadialGradientPaint(x,y,r,stops,colors);}}'''
sources['android/view/KeyEvent.java']='''package android.view;public final class KeyEvent {public static final int KEYCODE_DPAD_UP=19,KEYCODE_DPAD_DOWN=20,KEYCODE_DPAD_LEFT=21,KEYCODE_DPAD_RIGHT=22,KEYCODE_DPAD_CENTER=23,KEYCODE_ENTER=66,KEYCODE_BUTTON_A=96;}'''
def git(*args):
    return subprocess.check_output(['git','-C',str(ROOT),*args],text=True,encoding='utf-8')
SDK_REF='7ce4b11b9ad7f4466f15d99c377d0154e02cb689'
for path in git('ls-tree','-r','--name-only',SDK_REF,'--','sdk/src/main/java').splitlines():
    if path.endswith('.java'):sources[path.removeprefix('sdk/src/main/java/')]=git('show',SDK_REF+':'+path)
sources['tv/wanban/apps/plane/LegacyPlaneWarsGame.java']=git('show',SDK_REF+':apps/plane/src/main/java/tv/wanban/apps/plane/PlaneWarsGame.java').replace('PlaneWarsGame','LegacyPlaneWarsGame')
sources['tv/wanban/apps/plane/PreviousPlaneWarsGame.java']=git('show','855d62c612c3f67f48e2880d713c26980ba014c6:apps/plane/src/main/java/tv/wanban/apps/plane/PlaneWarsGame.java').replace('PlaneWarsGame','PreviousPlaneWarsGame')
files=[]
for name,content in sources.items():
    p=OUT/'src'/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content,encoding='utf-8');files.append(str(p))
files += [str(p) for p in (ROOT/'src/apps/plane/src/main/java').rglob('*.java')]
files += [str(ROOT/'tools/tests/PlaneChecks.java'),str(ROOT/'tools/tests/PlaneArsenalChecks.java')]
java_bin=Path(os.environ.get('JAVA_HOME',''))/'bin'
def tool(name):
    exe=java_bin/(name+'.exe');return str(exe) if exe.exists() else shutil.which(name)
subprocess.run([tool('javac'),'-encoding','UTF-8','-d',str(OUT/'classes'),*files],check=True)
result=subprocess.run([tool('java'),'-Djava.awt.headless=true','-Dpreview.dir='+str(PREVIEW),'-cp',str(OUT/'classes'),'tv.wanban.apps.plane.PlaneChecks'],capture_output=True,text=True,encoding='utf-8')
print(result.stdout,end='');print(result.stderr,end='');result.check_returncode()
(OUT/'test-report.json').write_text(json.dumps({'version':'0.2.2','sdk':'committed SDK v1','televisionTested':False,'stdout':result.stdout},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
