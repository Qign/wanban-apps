"""Run production Java rules and app with real SDK + desktop-only graphics adapters."""
import ast,json,os,subprocess,zipfile,hashlib
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
OUT=Path('D:/AI/Codex/wanban/check/bombyard-tests')
FORMAL=Path('D:/AI/Codex/wanban/design/炸弹小院')
def main():
    preview=FORMAL/'炸弹小院-运行预览-v0.1.0-v1';v=1
    while preview.exists():v+=1;preview=FORMAL/f'炸弹小院-运行预览-v0.1.0-v{v}'
    preview.mkdir(parents=True)
    tree=ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
    sources=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='SOURCES' for t in n.targets))
    sources={k:v for k,v in sources.items() if k.startswith('android/graphics/')}
    sources['android/graphics/Paint.java']=sources['android/graphics/Paint.java'].replace('ANTI_ALIAS_FLAG=1','ANTI_ALIAS_FLAG=1,FILTER_BITMAP_FLAG=2')
    sources['android/graphics/Typeface.java']=sources['android/graphics/Typeface.java'].replace('NORMAL=0','NORMAL=0,BOLD=1')
    sources['android/graphics/Bitmap.java']=sources['android/graphics/Bitmap.java'].replace('public enum Config','public void recycle(){} public int getWidth(){return image.getWidth();} public int getHeight(){return image.getHeight();} public enum Config')
    sources['android/graphics/BitmapFactory.java']='''package android.graphics;public final class BitmapFactory{public static Bitmap decodeStream(java.io.InputStream in){try{java.awt.image.BufferedImage b=javax.imageio.ImageIO.read(in);return b==null?null:new Bitmap(b);}catch(java.io.IOException ex){return null;}}}'''
    sources['android/graphics/Canvas.java']=sources['android/graphics/Canvas.java'].replace(' void setup(Paint p)', ' public void drawBitmap(Bitmap b,Object src,RectF r,Paint p){g.drawImage(b.image,(int)r.l,(int)r.t,(int)r.r,(int)r.b,0,0,b.image.getWidth(),b.image.getHeight(),null); }\n void setup(Paint p)')
    files=[]
    for name,body in sources.items():
        path=OUT/'src'/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(body,encoding='utf-8');files.append(str(path))
    files += [str(p) for p in (ROOT/'src/apps/bombyard/src/main/java').rglob('*.java')]
    files += [str(p) for p in (ROOT/'sdk/src/main/java').rglob('*.java')]
    files += [str(ROOT/'tools/tests/BombYardChecks.java'),str(ROOT/'tools/tests/BombYardPlaythrough.java'),str(ROOT/'tools/desktop/BombYardDesktop.java')]
    java=Path(os.environ.get('JAVA_HOME','D:/Developer/DevTools/jdk-17'))/'bin'
    subprocess.run([str(java/'javac.exe'),'-encoding','UTF-8','-d',str(OUT/'classes'),*files],check=True)
    jar=OUT/'bombyard-desktop.jar'
    with zipfile.ZipFile(jar,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('META-INF/MANIFEST.MF','Manifest-Version: 1.0\r\nMain-Class: android.graphics.BombYardDesktop\r\n\r\n')
        for p in sorted((OUT/'classes').rglob('*.class')):z.write(p,p.relative_to(OUT/'classes').as_posix())
        for p in sorted((ROOT/'src/apps/bombyard/src/main/assets').rglob('*')):
            if p.is_file():z.write(p,'assets/'+p.relative_to(ROOT/'src/apps/bombyard/src/main/assets').as_posix())
    result=subprocess.run([str(java/'java.exe'),'-Djava.awt.headless=true','-Dfile.encoding=UTF-8','-Dpreview.dir='+str(preview),'-cp',str(jar),'tv.wanban.apps.bombyard.BombYardChecks'],capture_output=True,text=True,encoding='utf-8')
    print(result.stdout);print(result.stderr,end='');(preview/'test-report.txt').write_text(result.stdout+result.stderr,encoding='utf-8');result.check_returncode()
    play=subprocess.run([str(java/'java.exe'),'-Xmx512m','-Djava.awt.headless=true','-Dfile.encoding=UTF-8','-Dpreview.dir='+str(preview),'-cp',str(jar),'tv.wanban.apps.bombyard.BombYardPlaythrough'],capture_output=True,text=True,encoding='utf-8')
    print(play.stdout);print(play.stderr,end='');(preview/'legal-playthrough.txt').write_text(play.stdout+play.stderr,encoding='utf-8');play.check_returncode()
    dest=FORMAL/'炸弹小院-桌面试玩-v0.1.0.jar';version=1
    while dest.exists() and dest.read_bytes()!=jar.read_bytes():version+=1;dest=FORMAL/f'炸弹小院-桌面试玩-v0.1.0-r{version}.jar'
    if not dest.exists():dest.write_bytes(jar.read_bytes())
    subprocess.run([str(java/'java.exe'),'-Djava.awt.headless=true','-jar',str(dest),'--smoke-test'],check=True)
    print('Desktop:',dest);print('Preview:',preview)
    (OUT/'latest-result.json').write_text(json.dumps({'desktop':str(dest),'preview':str(preview),'sha256':hashlib.sha256(dest.read_bytes()).hexdigest()},ensure_ascii=False,indent=2),encoding='utf-8')
if __name__=='__main__':main()
