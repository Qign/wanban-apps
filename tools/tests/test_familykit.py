"""Compile production rules/app, run regressions, archive a versioned desktop review."""
import ast
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[2]
FORMAL = Path('D:/AI/Codex/wanban/design/家庭工具箱')
OUT = Path(os.environ.get('FAMILYKIT_CHECK_OUT','D:/AI/Codex/wanban/check/familykit-010-tests'))

def main():
    version = json.loads((ROOT/'src/apps/familykit/manifest.json').read_text(encoding='utf-8'))['items'][0]['version']
    revision = 1
    while (FORMAL/f'家里有数-运行预览-v{version}-r{revision}').exists() or (FORMAL/f'家里有数-桌面试玩-v{version}-r{revision}.jar').exists():
        revision += 1
    preview = FORMAL/f'家里有数-运行预览-v{version}-r{revision}'
    preview.mkdir(parents=True)
    tree = ast.parse((ROOT/'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
    sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='SOURCES' for t in n.targets))
    sources = {k:v for k,v in sources.items() if k.startswith('android/graphics/')}
    sources['android/graphics/Canvas.java'] = sources['android/graphics/Canvas.java'].replace(
        'public void save(String name)', 'public int pixel(int x,int y){return image.getRGB(x,y);} public void save(String name)')
    sources['android/graphics/Paint.java'] = sources['android/graphics/Paint.java'].replace(
        'public Paint(int flags){}',
        'public Paint(int flags){} public float measureText(String s){return measureText(s,0,s.length());} public float measureText(String s,int a,int b){java.awt.Font f=new java.awt.Font("Microsoft YaHei",0,(int)size);return (float)f.getStringBounds(s.substring(a,b),new java.awt.font.FontRenderContext(null,true,true)).getWidth();}')
    files = []
    for name,body in sources.items():
        path = OUT/'src'/name
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_text(body,encoding='utf-8')
        files.append(str(path))
    files += [str(p) for p in (ROOT/'sdk/src/main/java').rglob('*.java')]
    files += [str(p) for p in (ROOT/'src/apps/familykit/src/main/java').rglob('*.java')]
    files += [str(ROOT/'tools/tests/FamilyToolsChecks.java'),str(ROOT/'tools/tests/FamilyKitChecks.java'),str(ROOT/'tools/desktop/FamilyKitDesktop.java')]
    java = Path(os.environ.get('JAVA_HOME','D:/Developer/DevTools/jdk-17'))/'bin'
    classes = OUT/f'classes-r{revision}'
    classes.mkdir(parents=True)
    subprocess.run([str(java/'javac.exe'),'-encoding','UTF-8','-d',str(classes),*files],check=True)
    jar = FORMAL/f'家里有数-桌面试玩-v{version}-r{revision}.jar'
    assert not jar.exists(), jar
    with zipfile.ZipFile(jar,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('META-INF/MANIFEST.MF',(chr(13)+chr(10)).join(['Manifest-Version: 1.0','Main-Class: android.graphics.FamilyKitDesktop','','']))
        for path in sorted(classes.rglob('*.class')):
            z.write(path,path.relative_to(classes).as_posix())
    subprocess.run([str(java/'java.exe'),'-cp',str(jar),'tv.wanban.apps.familykit.FamilyToolsChecks'],check=True)
    result = subprocess.run([str(java/'java.exe'),'-Xmx768m','-Djava.awt.headless=true','-Dfile.encoding=UTF-8','-Dpreview.dir='+str(preview),'-cp',str(jar),'tv.wanban.apps.familykit.FamilyKitChecks'],capture_output=True,text=True,encoding='utf-8')
    (preview/'test-report.txt').write_text(result.stdout+result.stderr,encoding='utf-8')
    print(result.stdout); print(result.stderr,end=''); result.check_returncode()
    subprocess.run([str(java/'java.exe'),'-Djava.awt.headless=true','-jar',str(jar),'--smoke-test'],check=True)
    report={'version':version,'desktop':str(jar),'preview':str(preview),'sha256':hashlib.sha256(jar.read_bytes()).hexdigest(),'television_tested':False}
    (OUT/'latest-result.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False,indent=2))

if __name__=='__main__':
    main()
