"""JDK playtest regression, legacy SDK compilation and formal desktop previews."""
import ast
import os
from pathlib import Path
import shutil
import subprocess

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
OUT = ROOT / 'build/dianbing-check'
FORMAL = Path('D:/AI/Codex/wanban/design/点兵三国')
PREVIEW = FORMAL / '点兵三国-玩法验证-v0.1.3'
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
# Use tracked published SDK, not the unrelated in-progress SDK changes in this worktree.
def git(*args):
    return subprocess.check_output(['git', '-c', 'safe.directory=' + ROOT.as_posix(), '-C', str(ROOT), *args])
for path in git('ls-tree', '-r', '--name-only', 'HEAD', '--', 'sdk/src/main/java').decode().splitlines():
    if path.endswith('.java'):
        dest = OUT / 'legacy-sdk' / Path(path).relative_to('sdk/src/main/java')
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(git('show', 'HEAD:' + path))
        files.append(str(dest))
files += [str(p) for p in (ROOT / 'apps/dianbing/src/main/java').rglob('*.java')]
files.append(str(HERE / 'DianBingChecks.java'))
javabin = Path(os.environ.get('JAVA_HOME', 'D:/Developer/DevTools/jdk-17')) / 'bin'
subprocess.run([str(javabin / 'javac.exe'), '-encoding', 'UTF-8', '-d', str(OUT / 'classes'), *files], check=True)
subprocess.run([str(javabin / 'java.exe'), '-Djava.awt.headless=true', '-Dpreview.dir=' + str(PREVIEW),
                '-cp', str(OUT / 'classes'), 'tv.wanban.apps.dianbing.DianBingChecks'], check=True)
print('Formal previews:', PREVIEW)
