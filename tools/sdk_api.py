"""Freeze the compiled public SDK and compare it with freshly compiled host classes.

No baseline-writing flag: contract changes require an explicit reviewed JSON edit.
The public InputSpec ABI is frozen; host extensions live outside this package.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile
from source_catalog import APP_INDEX

ROOT = Path(__file__).resolve().parents[1]
PREFIX = 'tv/wanban/sdk/'


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read_json(path):
    return json.loads(Path(path).read_text(encoding='utf-8-sig'))


def classfile(data):
    """Read JVM descriptors, access, generics, constants and dependencies (JDK 17)."""
    pos = 0

    def take(n):
        nonlocal pos
        value = data[pos:pos + n]
        require(len(value) == n, 'Truncated class file')
        pos += n
        return value

    def number(fmt):
        return struct.unpack('>' + fmt, take(struct.calcsize('>' + fmt)))[0]

    u1 = lambda: number('B')
    u2 = lambda: number('H')
    u4 = lambda: number('I')
    require(u4() == 0xcafebabe, 'Invalid class file')
    take(4)
    pool = [None] * u2()
    i = 1
    while i < len(pool):
        tag = u1()
        if tag == 1:
            pool[i] = take(u2()).replace(b'\xc0\x80', b'\0').decode('utf-8', 'surrogatepass')
        elif tag in (3, 4, 5, 6):
            pool[i] = number({3: 'i', 4: 'f', 5: 'q', 6: 'd'}[tag])
        elif tag in (7, 8, 16, 19, 20):
            pool[i] = (tag, u2())
        elif tag in (9, 10, 11, 12, 17, 18):
            pool[i] = (tag, u2(), u2())
        elif tag == 15:
            pool[i] = (tag, u1(), u2())
        else:
            raise ValueError('Unsupported constant pool tag ' + str(tag))
        i += 2 if tag in (5, 6) else 1

    def classname(index):
        return pool[pool[index][1]] if index else ''

    def attributes():
        return {pool[u2()]: take(u4()) for _ in range(u2())}

    flags, owner, parent = u2(), classname(u2()), classname(u2())
    api = {'class': {'flags': flags & 0x761f, 'super': parent,
                     'interfaces': [classname(u2()) for _ in range(u2())]}}
    for kind in ('field', 'method'):
        for _ in range(u2()):
            access, name, descriptor = u2(), pool[u2()], pool[u2()]
            attrs = attributes()
            if not access & 5:
                continue
            entry = {'flags': access, 'descriptor': descriptor}
            if 'Signature' in attrs:
                entry['signature'] = pool[struct.unpack('>H', attrs['Signature'])[0]]
            if 'ConstantValue' in attrs:
                value = pool[struct.unpack('>H', attrs['ConstantValue'])[0]]
                entry['constant'] = pool[value[1]] if isinstance(value, tuple) else value
            if 'Exceptions' in attrs:
                raw = attrs['Exceptions']
                entry['throws'] = [classname(struct.unpack_from('>H', raw, p)[0])
                                   for p in range(2, len(raw), 2)]
            api[kind + ' ' + name + descriptor] = entry
    attrs = attributes()
    if 'InnerClasses' in attrs:
        raw = attrs['InnerClasses']
        for offset in range(2, len(raw), 8):
            inner, _, _, access = struct.unpack_from('>HHHH', raw, offset)
            if inner and classname(inner) == owner:
                api['class']['inner_flags'] = access
    if 'Signature' in attrs:
        api['class']['signature'] = pool[struct.unpack('>H', attrs['Signature'])[0]]
    dependencies = set()
    for value in pool:
        if isinstance(value, tuple) and value[0] == 7:
            dependencies.add(pool[value[1]])
        elif isinstance(value, str):
            dependencies.update(re.findall(r'L([a-zA-Z_$][\w$]*(?:/[\w$]+)+)', value))
    return owner, api, dependencies


def surface(classes):
    result, dependencies = {}, set()
    path = Path(classes)
    if path.is_file():
        with zipfile.ZipFile(path) as bundle:
            entries = [bundle.read(n) for n in sorted(bundle.namelist())
                       if n.startswith(PREFIX) and n.endswith('.class')]
    else:
        entries = [p.read_bytes() for p in sorted((path / PREFIX).rglob('*.class'))]
    for data in entries:
        owner, api, refs = classfile(data)
        dependencies.update(refs)
        if api['class']['flags'] & 1:
            result[owner] = api
    require(result, 'No compiled public SDK classes at ' + str(classes))
    return result, dependencies


def differences(sdk, host):
    result = {}
    for owner in sorted(set(sdk) | set(host)):
        for member in sorted(set(sdk.get(owner, {})) | set(host.get(owner, {}))):
            left, right = sdk.get(owner, {}).get(member), host.get(owner, {}).get(member)
            if left != right:
                result[owner + '#' + member] = {'sdk': left, 'host': right}
    return result


def check_boundary(dependencies, public):
    dependencies = {ref.lstrip('[').removeprefix('L').removesuffix(';')
                    if ref.startswith('[') else ref for ref in dependencies}
    bad = sorted(ref for ref in dependencies if ref.startswith('tv/wanban/') and ref not in public)
    require(not bad, 'SDK depends on host/private types: ' + str(bad))
    third_party = sorted(ref for ref in dependencies if '/' in ref and
                         not ref.startswith(('java/', 'javax/', 'android/', PREFIX, '[')))
    require(not third_party, 'SDK depends on non-system types: ' + str(third_party))


def run(args):
    result = subprocess.run([str(arg) for arg in args], capture_output=True, text=True,
                            encoding='utf-8', errors='replace')
    require(result.returncode == 0, 'Command failed: ' + str(args[0]) + '\n' + result.stdout + result.stderr)
    return result.stdout


def java_tools(java_home=None):
    home = java_home or os.environ.get('JAVA_HOME')
    suffix = '.exe' if os.name == 'nt' else ''
    javac = Path(home) / ('bin/javac' + suffix) if home else shutil.which('javac')
    java = Path(home) / ('bin/java' + suffix) if home else shutil.which('java')
    require(javac and java, 'Set JAVA_HOME to JDK 17')
    return javac, java


def android_jar(repo, explicit=None):
    if explicit:
        return Path(explicit)
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    props = Path(repo) / 'local.properties'
    if not sdk and props.is_file():
        for line in props.read_text(encoding='utf-8').splitlines():
            if line.startswith('sdk.dir='):
                sdk = line.split('=', 1)[1].replace(chr(92) * 2, chr(92)).replace(chr(92) + ':', ':')
    require(sdk, 'Set ANDROID_HOME or provide --android-jar')
    jar = Path(sdk) / 'platforms/android-35/android.jar'
    require(jar.is_file(), 'Missing Android 35 jar: ' + str(jar))
    return jar


def array_values(java, helper, classes, jar, extra=None):
    lines = run([java, '-cp', os.pathsep.join(map(str, [helper, classes, jar, *([extra] if extra else [])])), 'SdkArrayValues'])
    return dict(line.split('=', 1) for line in lines.splitlines())


def compile_sdk(repo, output, jar, javac, deterministic=False):
    sources = sorted((Path(repo) / 'sdk/src/main/java').rglob('*.java'))
    require(sources, 'SDK sources missing')
    require(all('/tv/wanban/sdk/' in p.as_posix() for p in sources), 'SDK source outside tv.wanban.sdk')
    output.mkdir(parents=True)
    run([javac, '-encoding', 'UTF-8', '--release', '17', '-proc:none',
         *(['-g:none'] if deterministic else []), '-cp', jar, '-d', output, *sources])


def check_sdk(repo=ROOT, java_home=None, jar=None, host_classes=None, host_sdk_jar=None):
    repo = Path(repo)
    baseline = read_json(repo / 'sdk/api/public-v1.json')
    require(set(baseline['difference_notes']) == set(baseline['known_host_differences']),
            'Every known difference needs an explicit review note')
    javac, java = java_tools(java_home)
    jar = android_jar(repo, jar)
    with tempfile.TemporaryDirectory(prefix='wanban-sdk-api-') as temp:
        work = Path(temp)
        compiled = work / 'sdk'
        compile_sdk(repo, compiled, jar, javac)
        sdk, refs = surface(compiled)
        check_boundary(refs, sdk)
        delta = differences(baseline['classes'], sdk)
        require(not delta, 'Frozen SDK API changed:\n' + json.dumps(delta, indent=2))
        helper = work / 'helper'; helper.mkdir()
        run([javac, '-encoding', 'UTF-8', '-d', helper, repo / 'tools/sdk/SdkArrayValues.java'])
        arrays = array_values(java, helper, compiled, jar)
        require(arrays == baseline['arrays'], 'SDK public array constants changed')
        result = {'public_classes': len(sdk), 'top_level_types': len({n.split('$')[0] for n in sdk}),
                  'sdk_api_ok': True, 'dependency_boundary_ok': True}
        if host_classes is not None:
            host, _ = surface(host_classes)
            require(host_sdk_jar is not None, 'Provide the actual pinned --host-sdk-jar')
            shared, _ = surface(host_sdk_jar)
            release = read_json(repo / 'sdk/sdk.lock.json')
            require(hashlib.sha256(Path(host_sdk_jar).read_bytes()).hexdigest() == release['artifact_sha256'],
                    'Host SDK artifact differs from the pinned release')
            require(not (set(host) & set(shared)), 'Duplicate SDK classes in host sources')
            host.update(shared)
            host_only = sorted(set(host) - set(sdk))
            require(host_only == baseline['host_only_classes'], 'Host-only type inventory changed: ' + str(host_only))
            shared_host = {name: host[name] for name in sdk if name in host}
            actual = differences(sdk, shared_host)
            require(actual == baseline['known_host_differences'],
                    'Unreviewed SDK/host API drift (including stale exceptions):\n' +
                    json.dumps(differences(baseline['known_host_differences'], actual), indent=2))
            require(array_values(java, helper, host_classes, jar, host_sdk_jar) == arrays, 'Host/SDK array values differ')
            result.update(host_comparison_ok=True, known_differences=len(actual),
                          fully_interchangeable=not bool(actual), sdk_version=release['version'],
                          sdk_artifact_sha256=release['artifact_sha256'])
        return result


def channel_packages(repo):
    """Resolve the maintained channel's base + file without using legacy outlets."""
    repo = Path(repo).resolve()
    index = read_json(repo / APP_INDEX)
    current = {}
    ids = set()
    for item in index['items']:
        if item.get('kind', 'DEX') != 'DEX':
            continue
        require(item['id'] not in ids, 'Duplicate channel ID: ' + item['id'])
        ids.add(item['id'])
        relative = index.get('base', '') + item['file']
        path = PurePosixPath(relative)
        require(not path.is_absolute() and '..' not in path.parts and
                ':' not in relative and chr(92) not in relative,
                'Unsafe channel package path: ' + relative)
        package = (repo / relative).resolve()
        require(package.is_relative_to(repo / 'apps') and package.suffix == '.wba',
                'Channel package outside apps/: ' + relative)
        require(package.is_file(), 'Missing channel package: ' + relative)
        require(package not in current, 'Duplicate channel package: ' + relative)
        data = package.read_bytes()
        require(len(data) == item['size'] and hashlib.sha256(data).hexdigest() == item['sha256'],
                'Channel package size/hash mismatch: ' + relative)
        current[package] = {'id': item['id'], 'version': item['version']}
    require(current, 'No DEX packages in ' + APP_INDEX)
    return current


def audit_wbas(repo, host_apk):
    from app_dex import dex, check
    repo = Path(repo).resolve()
    current = channel_packages(repo)
    baseline = read_json(Path(repo) / 'sdk/api/public-v1.json')
    legacy = {'L' + name + ';' for name in baseline['host_only_classes']}
    rows = []
    for package in sorted((Path(repo) / 'apps').glob('*/*.wba')):
        with zipfile.ZipFile(package) as bundle:
            classes, types, methods, fields, _, _ = dex(bundle.read('app.dex'))
        require(not any(c.startswith('L' + PREFIX) for c in classes), 'Bundled SDK: ' + str(package))
        linkage_error = None
        try:
            check(package, host_apk)
        except ValueError as exc:
            linkage_error = str(exc)
        rows.append({'package': package.relative_to(repo).as_posix(),
                     'current_channel': package.resolve() in current,
                     'channel_entry': current.get(package.resolve()),
                     'linkage_error': linkage_error,
                     'sha256': hashlib.sha256(package.read_bytes()).hexdigest(),
                     'input_spec_refs': sorted({r for r in [*types, *methods, *fields]
                                               if r.startswith('L' + PREFIX + 'InputSpec')}),
                     'host_only_refs': sorted(set(types) & legacy)})
    require(rows, 'No WBA files to audit')
    require(sum(row['current_channel'] for row in rows) == len(current),
            'Channel package missing from retained WBA scan')
    return {'host_apk': str(Path(host_apk).resolve()),
            'host_sha256': hashlib.sha256(Path(host_apk).read_bytes()).hexdigest(),
            'packages_checked': len(rows),
            'channel_index': APP_INDEX, 'current_channel_packages': len(current),
            'linkage_failures': sum(row['linkage_error'] is not None for row in rows), 'packages': rows}


def check_apk_sdk(repo, host_apk):
    """Audit even SDK members not referenced by any retained WBA."""
    from app_dex import dex
    baseline = read_json(Path(repo) / 'sdk/api/public-v1.json')['classes']
    classes, methods, fields = set(), set(), set()
    with zipfile.ZipFile(host_apk) as bundle:
        for name in bundle.namelist():
            if re.fullmatch(r'classes[0-9]*\.dex', name):
                cs, _, _, _, ms, fs = dex(bundle.read(name))
                classes.update(cs); methods.update(ms); fields.update(fs)
    missing = []
    for owner, members in baseline.items():
        descriptor = 'L' + owner + ';'
        if descriptor not in classes:
            missing.append(descriptor)
        for key, entry in members.items():
            if key.startswith('method '):
                ref = descriptor + '->' + key.removeprefix('method ')
                if ref not in methods: missing.append(ref)
            elif key.startswith('field '):
                field = key.removeprefix('field ')
                ref = descriptor + '->' + field[:-len(entry['descriptor'])] + ':' + entry['descriptor']
                if ref not in fields: missing.append(ref)
    require(not missing, 'Actual APK lacks frozen SDK definitions: ' + str(missing))
    return {'public_classes': len(baseline), 'all_frozen_members_present': True}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=ROOT)
    parser.add_argument('--java-home')
    parser.add_argument('--android-jar', type=Path)
    parser.add_argument('--host-classes', type=Path, help='Fresh compileDebugJavaWithJavac output')
    parser.add_argument('--host-sdk-jar', type=Path, help='Pinned SDK JAR used by this host build')
    parser.add_argument('--host-apk', type=Path, help='Audit every retained WBA against this actual APK')
    parser.add_argument('--report', type=Path)
    args = parser.parse_args()
    result = check_sdk(args.repo, args.java_home, args.android_jar, args.host_classes, args.host_sdk_jar)
    if args.host_apk:
        result['apk_sdk'] = check_apk_sdk(args.repo, args.host_apk)
        result['wba_audit'] = audit_wbas(args.repo, args.host_apk)
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True)
        args.report.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({k: v for k, v in result.items() if k != 'wba_audit'}, ensure_ascii=False))
    if 'wba_audit' in result:
        print('WBA packages checked: ' + str(result['wba_audit']['packages_checked']))
        require(not result['wba_audit']['linkage_failures'], 'WBA linkage failures: ' +
                str(result['wba_audit']['linkage_failures']) + ' (see report)')


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as exc:
        print('[sdk-api] ERROR: ' + str(exc), file=sys.stderr)
        sys.exit(1)
