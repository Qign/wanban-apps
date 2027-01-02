"""Shared app snapshots, Java rule checks, Android build and WBA validation."""
from __future__ import annotations

import datetime as dt
import hashlib
import importlib.util
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import time
import uuid
import zipfile
from source_catalog import source_path, sync, APP_INDEX

EXCLUDED = {'build', '.gradle', '.git', '__pycache__'}
SEMVER = re.compile(r'^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$')
TOOL_FILES = ['tools/app.py', 'tools/app_pipeline.py', 'tools/app_publish.py',
              'tools/app_dex.py', 'tools/pack.py', 'tools/app_news.py', 'tools/source_catalog.py',
              'tools/sdk_api.py', 'tools/sdk_artifact.py', 'tools/sdk/SdkArrayValues.java',
              'tools/tests/test_sdk_api.py', 'tools/tests/test_sdk_artifact.py',
              'tools/APP_TOOL.md', 'tools/APP_DIRECTORIES.md', 'tools/app_layout.py',
              'tools/tests/test_app_layout.py', 'tools/app.local.example.json', 'tools/tests/test_app_tool.py']


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read(path):
    return json.loads(Path(path).read_text(encoding='utf-8-sig'))


def write(path, value):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    pending = path.with_suffix(path.suffix + '.pending')
    pending.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    os.replace(pending, path)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def inside(root, relative):
    require(isinstance(relative, str) and relative and chr(92) not in relative, 'Invalid relative path')
    pure = PurePosixPath(relative)
    require(not pure.is_absolute() and '..' not in pure.parts and ':' not in relative,
            f'Path escapes root: {relative}')
    path = (Path(root) / relative).resolve()
    require(path.is_relative_to(Path(root).resolve()), f'Path escapes root: {relative}')
    return path


def files(root, relative):
    root = Path(root).resolve()
    base = inside(root, relative)
    require(base.exists(), f'Missing input: {base}')
    paths = [base] if base.is_file() else sorted(base.rglob('*'))
    result = {}
    for path in paths:
        rel = path.relative_to(root)
        if set(rel.parts) & EXCLUDED:
            continue
        require(not path.is_symlink() and path.resolve().is_relative_to(root),
                f'Linked input is unsupported: {path}')
        if path.is_file():
            result[rel.as_posix()] = digest(path.read_bytes())
    return result


def copy_inputs(source, target, hashes):
    for relative, expected in hashes.items():
        payload = inside(source, relative).read_bytes()
        require(digest(payload) == expected, f'Input changed during snapshot: {relative}')
        dest = inside(target, relative)
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(payload)


def load_module(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def entry_at(root, module):
    require(re.fullmatch(r'[a-z][a-z0-9_-]*', module), 'Invalid module name')
    data = read(inside(root, f'src/apps/{module}/manifest.json'))
    require(data.get('version') == 2 and isinstance(data.get('items'), list) and len(data['items']) == 1,
            'Expected v2 single-entry manifest')
    return data['items'][0]


def catalog_row(index, app_id):
    require(index.get('version') == 2 and isinstance(index.get('items'), list), 'Invalid catalog')
    ids = [row['id'] for row in index['items']]
    require(len(ids) == len(set(ids)), 'Duplicate catalog IDs')
    return next((row for row in index['items'] if row['id'] == app_id), None)


def next_version(row):
    if not row:
        return '0.1.0'
    value = row['version']
    require(SEMVER.fullmatch(value), f'Invalid channel version: {value}')
    a, b, c = map(int, value.split('.'))
    return f'{a}.{b}.{c + 1}'


def environment(local):
    env = os.environ.copy()
    for key, option in (('JAVA_HOME', 'java_home'), ('ANDROID_HOME', 'android_home'),
                        ('GRADLE_USER_HOME', 'gradle_home')):
        if local.get(option):
            env[key] = str(local[option])
    if env.get('JAVA_HOME'):
        env['PATH'] = str(Path(env['JAVA_HOME']) / 'bin') + os.pathsep + env.get('PATH', '')
    env['PYTHONIOENCODING'] = 'utf-8'
    return env


def command(args, cwd, env=None, log=None):
    result = subprocess.run([str(v) for v in args], cwd=cwd, env=env, capture_output=True,
                            text=True, encoding='utf-8', errors='replace')
    output = result.stdout + result.stderr
    if log:
        Path(log).write_text(output, encoding='utf-8')
    require(result.returncode == 0,
            f'Command failed ({result.returncode}): {args[0]}\n{output[-5000:]}')
    return result.stdout.strip()


def inspect(root, module, entry, pack, local):
    pack.validate_entry(entry, entry['version'])
    warnings = []
    for field in ('category', 'desc', 'instructions', 'releaseNotes'):
        if not isinstance(entry.get(field), str) or not entry[field].strip():
            warnings.append(f'metadata.{field}: omitted; supply it or document the reason before publishing')
    if local.get('metadata_checker'):
        checker = load_module('app_metadata', Path(local['metadata_checker']))
        dictionary = checker.category_dictionary(Path(local.get('host_repo', '')))
        if entry.get('category') and dictionary.get(entry['type']):
            require(entry['category'] in dictionary[entry['type']], 'Unknown category code')
    for field in ('icon', 'cover'):
        value = entry.get(field)
        if value and not value.startswith(('https://', 'http://')):
            require(inside(root, value).is_file(), f'Missing {field}: {value}')
    audio = inside(root, f'src/apps/{module}/src/main/assets/audio')
    if 'audio' in entry.get('capabilities', []) and not (audio.is_dir() and any(audio.iterdir())):
        warnings.append('audio.empty: audio declared but no packaged audio files; device sound is unverified')
    return warnings


def snapshot(repo, module, local, for_build=False, version=None, notes=None, catalog_override=None):
    require(not sync(repo, only=[APP_INDEX], check=True),
            "Catalog outlets differ; run tools/source_catalog.py after reviewing canonical sources")
    entry = entry_at(repo, module)
    config_path = repo / f'src/apps/{module}/dev.json'
    config = read(config_path) if config_path.is_file() else {'checks': []}
    hashes = {}
    paths = [f'src/apps/{module}', 'sdk', 'build.gradle.kts', 'gradle.properties',
             'settings.gradle.kts', 'gradle', 'gradlew', 'gradlew.bat', *TOOL_FILES]
    for check in config.get('checks', []):
        require(check.get('type') == 'java', 'Only Java rule checks are supported in v1')
        paths.extend(check['sources'])
    for field in ('icon', 'cover'):
        value = entry.get(field)
        if value and not value.startswith(('https://', 'http://')):
            paths.append(value)
    for path in paths:
        hashes.update(files(repo, path))
    index = catalog_override if catalog_override is not None else read(source_path(repo, 'index.json'))
    current = catalog_row(index, entry['id'])
    if for_build:
        target = version or next_version(current)
        require(SEMVER.fullmatch(target), 'Expected major.minor.patch version')
        require(target == next_version(current), 'Version must be channel patch + 1 (first: 0.1.0)')
        entry = dict(entry, version=target)
    if notes:
        entry['releaseNotes'] = notes
    run = repo / 'build/app-tool' / module / (dt.datetime.now().strftime('%Y%m%d-%H%M%S') + '-' + uuid.uuid4().hex[:8])
    stage = run / 'stage'
    stage.mkdir(parents=True)
    print('[app] run: ' + str(run / 'state.json'), flush=True)
    copy_inputs(repo, stage, hashes)
    write(stage / f'src/apps/{module}/manifest.json', {'version': 2, 'items': [entry]})
    # Keep repository declarations, configure only the SDK and the selected app.
    prefix = (stage / 'settings.gradle.kts').read_text(encoding='utf-8').split('rootProject.name')[0]
    agp = re.search(r'id\("com.android.library"\) version "([^"]+)"',
                    (stage / 'build.gradle.kts').read_text(encoding='utf-8'))
    require(agp, 'Cannot resolve the declared Android library plugin version')
    resolution = ('pluginManagement { resolutionStrategy { eachPlugin { '
                  'if (requested.id.id == "com.android.library") '
                  f'useModule("com.android.tools.build:gradle:{agp[1]}")' + ' } }')
    prefix = prefix.replace('pluginManagement {', resolution, 1)
    (stage / 'settings.gradle.kts').write_text(
        prefix + f'\nrootProject.name = "AppCandidate"\ninclude(":sdk", ":apps:{module}")\n'
        f'project(":apps:{module}").projectDir = file("src/apps/{module}")\n', encoding='utf-8')
    write(source_path(stage, 'index.json'), {**index, 'items': [current] if current else []})
    sync(stage, only=[APP_INDEX])
    history = f'apps/{entry["id"]}'
    state = {'schemaVersion': 1, 'module': module, 'entry': entry, 'config': config,
             'repo': str(repo), 'run': str(run), 'inputs': hashes,
             'catalog_before': digest(source_path(repo, 'index.json').read_bytes()),
             'history_before': files(repo, history) if (repo / history).exists() else {},
             'warnings': [], 'steps': {}, 'published': False, 'television_tested': False}
    write(run / 'state.json', state)
    return state


def save(state):
    write(Path(state['run']) / 'state.json', state)
    if state.get('artifact_dir'):
        write(Path(state['artifact_dir']) / 'report.json', state)


def step(state, name, action):
    if state['steps'].get(name, {}).get('ok'):
        return
    print(f'[app] {name}', flush=True)
    started = time.monotonic()
    try:
        action()
    except BaseException as exc:
        state['steps'][name] = {'ok': False, 'seconds': round(time.monotonic() - started, 3), 'error': str(exc)}
        save(state)
        raise
    state['steps'][name] = {'ok': True, 'seconds': round(time.monotonic() - started, 3)}
    save(state)


def check_candidate(state, local):
    run = Path(state['run']); stage = run / 'stage'
    pack = load_module('app_pack', stage / 'tools/pack.py')
    state['warnings'] = inspect(stage, state['module'], state['entry'], pack, local)
    env = environment(local)
    sdk_checker = load_module('candidate_sdk_api', stage / 'tools/sdk_api.py')
    sdk_root = env.get('ANDROID_HOME') or env.get('ANDROID_SDK_ROOT')
    jar = Path(sdk_root) / 'platforms/android-35/android.jar' if sdk_root else None
    state['sdk_api'] = sdk_checker.check_sdk(stage, env.get('JAVA_HOME'), jar)
    artifact = load_module('candidate_sdk_artifact', stage / 'tools/sdk_artifact.py')
    state['sdk_release'] = artifact.validate_lock(stage)
    for i, check in enumerate(state['config'].get('checks', [])):
        classes = run / f'checks-{i}'
        classes.mkdir(exist_ok=True)
        java_bin = Path(env['JAVA_HOME']) / 'bin' if env.get('JAVA_HOME') else None
        javac = java_bin / ('javac.exe' if os.name == 'nt' else 'javac') if java_bin else 'javac'
        java = java_bin / ('java.exe' if os.name == 'nt' else 'java') if java_bin else 'java'
        command([javac, '-encoding', 'UTF-8', '-d', classes,
                 *[inside(stage, p) for p in check['sources']]], stage, env, run / f'check-{i}-compile.log')
        output = command([java, '-ea', '-cp', classes, check['main']], stage, env, run / f'check-{i}.log')
        print(output, flush=True)
    if not state['config'].get('checks'):
        state['warnings'].append('checks.absent: no game-specific rule checks configured')
    save(state)


def validate_bundle(stage, module, package, pack):
    entry = entry_at(stage, module)
    with zipfile.ZipFile(package) as bundle:
        require(bundle.testzip() is None, 'Corrupt package')
        infos = bundle.infolist(); names = [i.filename for i in infos]
        require(len(names) == len(set(names)), 'Duplicate package entries')
        require(len(names) <= pack.MAX_PACKAGE_ENTRIES and
                sum(i.file_size for i in infos) <= pack.MAX_UNPACKED_BYTES and
                package.stat().st_size <= pack.MAX_PACKAGE_BYTES, 'Package budget exceeded')
        require({'manifest.json', 'app.dex'} <= set(names), 'Missing manifest or dex')
        for info in infos:
            inside(stage, info.filename)
            require(info.filename in ('manifest.json', 'app.dex') or
                    (info.filename.startswith('assets/') and Path(info.filename).suffix.lower() not in
                     {'.dex', '.so', '.jar', '.apk'}), 'Forbidden package content')
            require(not ((info.external_attr >> 16) & 0o111), 'Executable ZIP member')
        require(json.loads(bundle.read('manifest.json'))['items'] == [entry], 'Package manifest differs')
        expected = files(stage, f'src/apps/{module}/src/main/assets') if (stage / f'src/apps/{module}/src/main/assets').exists() else {}
        actual_assets = {n for n in names if n.startswith('assets/')}
        prefix = f'src/apps/{module}/src/main/'
        require(actual_assets == {p.removeprefix(prefix) for p in expected}, 'Asset set differs')
        for path, sha in expected.items():
            require(digest(bundle.read(path.removeprefix(prefix))) == sha, f'Asset bytes differ: {path}')
        classes = pack.dex_defined_classes(bundle.read('app.dex'))
        require('L' + entry['entry'].replace('.', '/') + ';' in classes, 'Missing entry class')
        require(not any(c.startswith(('Ltv/wanban/sdk/', 'Landroid/', 'Ljava/awt/')) for c in classes),
                'Bundled SDK or desktop classes')
    row = catalog_row(read(source_path(stage, 'index.json')), entry['id'])
    require({k: v for k, v in row.items() if k not in {'file', 'size', 'sha256', 'url'}} == entry,
            'Catalog metadata differs')
    require(row['size'] == package.stat().st_size and row['sha256'] == digest(package.read_bytes()),
            'Catalog digest differs')
    return len(classes)


def build_candidate(state, local, online=False):
    run = Path(state['run']); stage = run / 'stage'; module = state['module']
    env = environment(local)
    gradle = local.get('gradle') or stage / ('gradlew.bat' if os.name == 'nt' else 'gradlew')
    command([gradle, f':apps:{module}:assembleRelease', f':apps:{module}:lintRelease',
             ':sdk:assembleRelease', '-PpythonExecutable=' + os.sys.executable,
             '--no-daemon', '--console=plain', *([] if online else ['--offline'])],
            stage, env, run / 'gradle.log')
    pack = load_module('candidate_pack', stage / 'tools/pack.py')
    work = run / 'dex'; work.mkdir()
    with zipfile.ZipFile(stage / f'src/apps/{module}/build/outputs/aar/{module}-release.aar') as bundle:
        (work / 'app.jar').write_bytes(bundle.read('classes.jar'))
    artifact = load_module('candidate_sdk_artifact', stage / 'tools/sdk_artifact.py')
    artifact.validate_lock(stage)
    pinned = artifact.artifact_path(stage)
    require(digest(pinned.read_bytes()) == state['sdk_release']['artifact_sha256'], 'D8 SDK pin changed')
    (work / 'sdk.jar').write_bytes(pinned.read_bytes())
    sdk = Path(env.get('ANDROID_HOME') or env.get('ANDROID_SDK_ROOT') or pack.find_android_sdk())
    command([pack.find_d8(sdk), '--release', '--lib', pack.compile_options(sdk),
             '--classpath', work / 'sdk.jar', '--min-api', '26', '--output', work, work / 'app.jar'],
            stage, env, run / 'd8.log')
    package = pack.build_wba(module, state['entry'], work / 'classes.dex')
    base = read(source_path(stage, 'index.json'))
    pack.update_index(state['entry'], package, base.get('repo', pack.RAW_BASE_DEFAULT),
                      base.get('base', 'apps/'), base.get('proxy', ''))
    state['dex_classes'] = validate_bundle(stage, module, package, pack)
    if local.get('metadata_checker'):
        checker = load_module('candidate_metadata', Path(local['metadata_checker']))
        audit = checker.audit(stage, Path(local.get('host_repo', '')), module)
        write(run / 'metadata.json', audit)
        require(not audit['errors'], str(audit['errors']))
        state['metadata_audit'] = audit
        known_fields = ('category', 'desc', 'instructions', 'releaseNotes')
        for warning in audit['warnings']:
            if not any('optional ' + field + ' omitted' in warning for field in known_fields):
                state['warnings'].append('metadata.audit: ' + warning)
    else:
        state['warnings'].append('metadata.external: knowledge-base metadata checker not configured')
    if local.get('host_apk'):
        scanner = load_module('candidate_linkage', stage / 'tools/app_dex.py')
        state['host_linkage'] = scanner.check(package, Path(local['host_apk']))
    else:
        state['warnings'].append('host.unchecked: actual host APK linkage was not checked')
    repo = Path(state['repo'])
    require(digest(source_path(repo, 'index.json').read_bytes()) == state['catalog_before'], 'Working catalog changed during build')
    for relative, sha in state['history_before'].items():
        require(digest(inside(repo, relative).read_bytes()) == sha, 'Historical package changed')
    state['working_catalog_unchanged'] = True
    state['historical_packages_unchanged'] = True
    state['package'] = str(package)
    state['package_sha256'] = digest(package.read_bytes())
    state['package_bytes'] = package.stat().st_size
    require(local.get('design_root') and state['config'].get('designName'),
            'Configure design_root and src/apps/<module>/dev.json designName')
    game = inside(Path(local['design_root']), state['config']['designName'])
    require(game.is_dir(), f'Create the formal game directory first: {game}')
    version = state['entry']['version']; revision = 1
    while (game / f'开发工具-候选-v{version}-r{revision}').exists():
        revision += 1
    dest = game / f'开发工具-候选-v{version}-r{revision}'; dest.mkdir()
    target = dest / f"{state['config']['designName']}-候选-v{version}.wba"
    target.write_bytes(package.read_bytes())
    require(digest(target.read_bytes()) == state['package_sha256'], 'Formal archive copy differs')
    state['artifact_dir'] = str(dest); state['formal_package'] = str(target)
    state['snapshot_hashes'] = {**files(stage, f'src/apps/{module}'), **files(stage, 'sdk')}
    state['candidate_inputs'] = {p: digest(inside(stage, p).read_bytes()) for p in state['inputs']}
    save(state)


def verify_candidate(state):
    require(state['steps'].get('build', {}).get('ok'), 'No successful candidate build')
    stage = Path(state['run']) / 'stage'
    require(digest(Path(state['package']).read_bytes()) == state['package_sha256'], 'Candidate package changed')
    require(digest(Path(state['formal_package']).read_bytes()) == state['package_sha256'], 'Formal candidate changed')
    current = {**files(stage, f"src/apps/{state['module']}"), **files(stage, 'sdk')}
    require(current == state['snapshot_hashes'], 'Candidate source snapshot changed; build again')
    require(all(digest(inside(stage, p).read_bytes()) == sha for p, sha in state['candidate_inputs'].items()),
            'Candidate build/resource/tool snapshot changed; build again')
