#!/usr/bin/env python3
"""Exercise production PetRush rules and render desktop previews against the current host SDK."""
import ast
import json
import os
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "build/petrush-check"
PREVIEW = Path("D:/AI/Codex/wanban/design/萌宠大暴走/萌宠大暴走-运行预览-v0.1.6")
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW.mkdir(parents=True, exist_ok=True)
tree = ast.parse((ROOT / "tools/tests/test_frozenwinter.py").read_text(encoding="utf-8"))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == "SOURCES" for t in n.targets))
sources = {k: v for k, v in sources.items() if k.startswith("android/graphics/")}
sources["android/graphics/Paint.java"] = sources["android/graphics/Paint.java"].replace(
    "ANTI_ALIAS_FLAG=1", "ANTI_ALIAS_FLAG=1,DITHER_FLAG=2").replace(
    "public enum Style", "public enum Cap {ROUND,BUTT} public void setStrokeCap(Cap c){} public enum Style")
sources["android/graphics/Typeface.java"] = """package android.graphics;public class Typeface {
public static final int NORMAL=0,BOLD=1;public boolean serif,bold;
public static Typeface create(String n,int s){Typeface t=new Typeface();t.serif=n.equals("serif");t.bold=s==1;return t;}}"""
sources["android/graphics/Path.java"] = sources["android/graphics/Path.java"].replace(
    "public void cubicTo", "public void quadTo(float a,float b,float x,float y){value.quadTo(a,b,x,y);}public void cubicTo")
sources["android/graphics/Bitmap.java"] = sources["android/graphics/Bitmap.java"].replace(
    "public enum Config", "boolean recycled;public boolean isRecycled(){return recycled;}public void recycle(){recycled=true;}public enum Config")
sources["android/graphics/Canvas.java"] = sources["android/graphics/Canvas.java"].replace(
    "Font.PLAIN,(int)p.size", "p.face!=null&&p.face.bold?Font.BOLD:Font.PLAIN,(int)p.size").replace(
    " public void drawColor(", """ public void translate(float x,float y){g.translate(x,y);}
 public void drawRoundRect(float l,float t,float r,float b,float rx,float ry,Paint p){drawRoundRect(new RectF(l,t,r,b),rx,ry,p);}
 public void drawOval(float l,float t,float r,float b,Paint p){drawOval(new RectF(l,t,r,b),p);}
 public void drawPoints(float[] a,int off,int count,Paint p){for(int i=off;i<off+count;i+=2)drawCircle(a[i],a[i+1],p.width/2,p);}
 public void drawColor(""")
sources["android/view/KeyEvent.java"] = """package android.view;public final class KeyEvent {
public static final int KEYCODE_DPAD_UP=19,KEYCODE_DPAD_DOWN=20,KEYCODE_DPAD_CENTER=23,KEYCODE_ENTER=66,KEYCODE_BACK=4;}"""
# JSON loading is an Android API. Desktop tests use the production fallback copy;
# the real packaged asset is checked below, and Android compilation checks its API.
sources["org/json/JSONObject.java"] = """package org.json;public class JSONObject {
public JSONObject(String s){throw new UnsupportedOperationException("Android asset API");}
public String optString(String k,String d){return d;}public JSONObject optJSONObject(String k){return null;}
public JSONArray optJSONArray(String k){return null;}}"""
sources["org/json/JSONArray.java"] = """package org.json;public class JSONArray {
public int length(){return 0;}public String optString(int i,String d){return d;}}"""
sdk_root = ROOT / "sdk/src/main/java"
for path in sdk_root.rglob("*.java"):
    sources[path.relative_to(sdk_root).as_posix()] = path.read_text(encoding="utf-8")
files = []
for name, content in sources.items():
    path = OUT / "src" / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    files.append(str(path))
files += [str(p) for p in (ROOT / "src/apps/petrush/src/main/java").rglob("*.java")]
files += [str(ROOT / "tools/tests/PetRushChecks.java"), str(ROOT / "tools/tests/PetRushBalanceChecks.java")]
baseline = subprocess.check_output(["git", "-c", "safe.directory=" + ROOT.as_posix(), "-C", str(ROOT),
    "show", "f4ab9b0:apps/petrush/src/main/java/tv/wanban/apps/petrush/PetRushGame.java"], text=True, encoding="utf-8")
baseline_path = OUT / "src/tv/wanban/apps/petrush/PetRushPreviousGame.java"
baseline_path.parent.mkdir(parents=True, exist_ok=True)
baseline_path.write_text(baseline.replace("PetRushGame", "PetRushPreviousGame"), encoding="utf-8")
files.append(str(baseline_path))
java_bin = Path(os.environ.get("JAVA_HOME", "")) / "bin"
def tool(name):
    exe = java_bin / (name + ".exe")
    return str(exe) if exe.exists() else shutil.which(name)
subprocess.run([tool("javac"), "-encoding", "UTF-8", "-d", str(OUT / "classes"), *files], check=True)
result = subprocess.run([tool("java"), "-Djava.awt.headless=true", "-Dpreview.dir=" + str(PREVIEW),
                         "-cp", str(OUT / "classes"), "tv.wanban.apps.petrush.PetRushChecks"],
                        capture_output=True, text=True, encoding="utf-8")
print(result.stdout, end="")
print(result.stderr, end="")
result.check_returncode()
balance = subprocess.run([tool("java"), "-Djava.awt.headless=true", "-Dbalance.dir=" + str(OUT),
                         "-cp", str(OUT / "classes"), "tv.wanban.apps.petrush.PetRushBalanceChecks"],
                        capture_output=True, text=True, encoding="utf-8")
print(balance.stdout, end="")
print(balance.stderr, end="")
balance.check_returncode()
asset = json.loads((ROOT / "src/apps/petrush/src/main/assets/petrush/strings.json").read_text(encoding="utf-8"))
assert asset["ready"]["hint"] == "上下换道吃鱼干，连躲 5 组额外 +5 分"
(OUT / "test-report.json").write_text(json.dumps({"version": "0.1.6", "sdk": "current host SDK (0.5.6.4)",
    "televisionTested": False, "desktopJson": "fallback copy; packaged JSON validated separately",
    "balance": json.loads((OUT / "balance-report.json").read_text(encoding="utf-8")),
    "stdout": result.stdout}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
