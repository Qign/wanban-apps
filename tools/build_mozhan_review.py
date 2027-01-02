"""Archive local 0.5.0 review artifacts. Does not publish or replace history."""
import hashlib
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import zipfile

sys.stdout.reconfigure(encoding='utf-8')
ROOT = Path(__file__).resolve().parents[1]
OUT = Path('D:/AI/Codex/wanban/check/mozhan-050')
FORMAL = Path('D:/AI/Codex/wanban/design/字阵墨战/字阵墨战-征战山河-v0.5.0')
FORMAL.mkdir(parents=True, exist_ok=True)
JDK = Path(os.environ.get('JAVA_HOME', 'D:/Developer/DevTools/jdk-17')) / 'bin'
report = json.loads((OUT / 'test-report.json').read_text(encoding='utf-8'))
for name, digest in report['production_sources'].items():
    assert hashlib.sha256((ROOT / name).read_bytes()).hexdigest() == digest, 'Run test_mozhan.py after source changes'

def preserve(path, data):
    candidate = path
    revision = 2
    while candidate.exists() and candidate.read_bytes() != data:
        candidate = path.with_name(path.stem + '-r' + str(revision) + path.suffix)
        revision += 1
    if not candidate.exists():
        candidate.write_bytes(data)
    return candidate

def add(archive, name, data):
    info = zipfile.ZipInfo(name, (2027, 1, 2, 0, 0, 0))
    info.compress_type = zipfile.ZIP_DEFLATED
    archive.writestr(info, data)

desktop = ROOT / 'tools/desktop/MozhanDesktop.java'
subprocess.run([str(JDK / 'javac.exe'), '-encoding', 'UTF-8', '-cp', str(OUT / 'classes'),
                '-d', str(OUT / 'classes'), str(desktop)], check=True)
jar_bytes = io.BytesIO()
with zipfile.ZipFile(jar_bytes, 'w') as z:
    add(z, 'META-INF/MANIFEST.MF', ('Manifest-Version: 1.0' + chr(13) + chr(10) +
        'Main-Class: android.graphics.MozhanDesktop' + chr(13) + chr(10) * 2).encode())
    for p in sorted((OUT / 'classes').rglob('*.class')):
        if 'Checks' not in p.name:
            add(z, p.relative_to(OUT / 'classes').as_posix(), p.read_bytes())
    for p in sorted((ROOT / 'src/apps/zizhenmozhan/src/main/assets').glob('*.webp')):
        # Decode once for Java2D. The actual production test loads original WebP, and WBA keeps WebP.
        image = subprocess.run(['ffmpeg', '-v', 'error', '-i', str(p), '-frames:v', '1',
                                '-f', 'image2pipe', '-c:v', 'png', 'pipe:1'], capture_output=True, check=True).stdout
        add(z, 'desktop-assets/' + p.stem + '.png', image)
jar = preserve(FORMAL / '字阵墨战-桌面试玩-v0.5.0.jar', jar_bytes.getvalue())
subprocess.run([str(JDK / 'java.exe'), '-Dfile.encoding=UTF-8', '-Djava.awt.headless=true',
                '-jar', str(jar), '--smoke-test'], check=True)

wba = ROOT / 'apps/tv.wanban.zizhenmozhan/0.5.0.wba'
if not wba.exists():
    raise SystemExit('Build the 0.5.0 WBA before archiving')
package = preserve(FORMAL / '字阵墨战-电视试玩-v0.5.0.wba', wba.read_bytes())
preserve(FORMAL / '字阵墨战-本地验证-v0.5.0.json', (OUT / 'test-report.json').read_bytes())
sources = io.BytesIO()
with zipfile.ZipFile(sources, 'w') as z:
    for p in sorted((ROOT / 'src/apps/zizhenmozhan').rglob('*')):
        if p.is_file() and 'build' not in p.relative_to(ROOT).parts:
            add(z, p.relative_to(ROOT).as_posix(), p.read_bytes())
    for p in sorted((ROOT / 'sdk/src/main/java').rglob('*.java')):
        add(z, p.relative_to(ROOT).as_posix(), p.read_bytes())
    for name in ['tools/tests/MozhanChecks.java', 'tools/tests/test_mozhan.py',
                 'tools/tests/mozhan_graphics.py', 'tools/desktop/MozhanDesktop.java',
                 'tools/build_mozhan_review.py']:
        add(z, name, (ROOT / name).read_bytes())
source_zip = preserve(FORMAL / '字阵墨战-源码与验证-v0.5.0.zip', sources.getvalue())
print(json.dumps({'desktop': str(jar), 'wba': str(package), 'sources': str(source_zip),
                  'wba_bytes': wba.stat().st_size, 'sha256': hashlib.sha256(wba.read_bytes()).hexdigest(),
                  'published': False}, ensure_ascii=False, indent=2))
