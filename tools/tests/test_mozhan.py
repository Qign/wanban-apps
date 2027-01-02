"""Compile production Mozhan sources, run integration checks, render formal previews."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
from mozhan_graphics import SOURCES

sys.stdout.reconfigure(encoding='utf-8')
ROOT = Path(__file__).resolve().parents[2]
OUT = Path(os.environ.get('MOZHAN_CHECK_OUT', 'D:/AI/Codex/wanban/check/mozhan-050'))
FORMAL = Path('D:/AI/Codex/wanban/design/字阵墨战/字阵墨战-征战山河-v0.5.0')
PREVIEW = FORMAL / '运行预览'
PREVIEW.mkdir(parents=True, exist_ok=True)
files = []
for name, source in SOURCES.items():
    target = OUT / 'src' / name
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(source, encoding='utf-8')
    files.append(str(target))
files += [str(p) for p in (ROOT / 'sdk/src/main/java').rglob('*.java')]
files += [str(p) for p in (ROOT / 'src/apps/zizhenmozhan/src/main/java').rglob('*.java')]
files += [str(ROOT / 'tools/tests/MozhanChecks.java')]
desktop = ROOT / 'tools/desktop/MozhanDesktop.java'
if desktop.exists():
    files.append(str(desktop))
java = Path(os.environ.get('JAVA_HOME', 'D:/Developer/DevTools/jdk-17')) / 'bin'
subprocess.run([str(java / 'javac.exe'), '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
env = dict(os.environ, MOZHAN_FFMPEG=shutil.which('ffmpeg') or 'ffmpeg')
result = subprocess.run([str(java / 'java.exe'), '-ea', '-Xmx512m', '-Dfile.encoding=UTF-8', '-Djava.awt.headless=true',
                         '-Dpreview.dir=' + str(PREVIEW), '-Dasset.dir=' + str(ROOT / 'src/apps/zizhenmozhan/src/main/assets'),
                         '-cp', str(OUT / 'classes'), 'tv.wanban.apps.zizhenmozhan.MozhanChecks'],
                        env=env, capture_output=True, text=True, encoding='utf-8')
print(result.stdout, end='')
print(result.stderr, end='')
result.check_returncode()
report = json.loads(result.stdout.strip().splitlines()[-1])
report['television_tested'] = False
report['phone_tested'] = False
report['production_sources'] = {p.relative_to(ROOT).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
                                for p in sorted((ROOT / 'src/apps/zizhenmozhan/src/main/java').rglob('*.java'))}
(OUT / 'test-report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2) + chr(10), encoding='utf-8')
