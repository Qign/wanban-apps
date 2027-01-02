"""Production gameplay, host SDK parity and formal desktop previews."""
import ast
import os
from pathlib import Path
import shutil
import subprocess

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
OUT = ROOT / 'build/dianbing-check'
FORMAL = Path('D:/AI/Codex/wanban/design/点兵三国')
PREVIEW = FORMAL / '点兵三国-玩法验证-v0.1.5'
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW.mkdir(parents=True, exist_ok=True)
tree = ast.parse((ROOT / 'tools/tests/test_frozenwinter.py').read_text(encoding='utf-8'))
sources = next(ast.literal_eval(n.value) for n in tree.body if isinstance(n, ast.Assign)
               and any(isinstance(t, ast.Name) and t.id == 'SOURCES' for t in n.targets))
sources = {k: v for k, v in sources.items() if k.startswith('android/graphics/')}
files = []
for name, content in sources.items():
    p = OUT / 'src' / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding='utf-8')
    files.append(str(p))
sdk = ROOT / 'sdk/src/main/java'
host_sdk = ROOT.parent / 'wanban-tv/app/src/main/java'
for path in sdk.rglob('*.java'):
    # InputSpec is a separate lightweight helper in the package SDK; host's
    # variant depends on its built-in GameRegistry/GameMetadata. InputActions
    # has extra host-only tokens; this game uses the shared move/confirm names.
    if host_sdk.exists() and path.name not in ('InputSpec.java', 'InputActions.java'):
        assert path.read_bytes() == (host_sdk / path.relative_to(sdk)).read_bytes(), 'SDK mismatch: ' + str(path)
    files.append(str(path))
files += [str(p) for p in (ROOT / 'src/apps/dianbing/src/main/java').rglob('*.java')]
files.append(str(HERE / 'DianBingChecks.java'))
files.append(str(HERE / 'DianBingPursuitChecks.java'))
javabin = Path(os.environ.get('JAVA_HOME', 'D:/Developer/DevTools/jdk-17')) / 'bin'
subprocess.run([str(javabin / 'javac.exe'), '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
subprocess.run([str(javabin / 'java.exe'), '-Djava.awt.headless=true', '-Dpreview.dir=' + str(PREVIEW),
                '-cp', str(OUT / 'classes'), 'tv.wanban.apps.dianbing.DianBingChecks'], check=True)
subprocess.run([str(javabin / 'java.exe'), '-Djava.awt.headless=true', '-Dpreview.dir=' + str(PREVIEW),
                '-Dlegacy.fixtures=' + str(HERE / 'fixtures/dianbing-014-saves.txt'),
                '-cp', str(OUT / 'classes'), 'tv.wanban.apps.dianbing.DianBingPursuitChecks'], check=True)
print('Formal previews:', PREVIEW)
