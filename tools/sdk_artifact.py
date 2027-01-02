"""Build the pinned public SDK JAR; never rewrite a release lock or an artifact.

Both Gradle consumers and D8 use this JAR. Source, toolchain and output hashes
are independent of API compatibility: an implementation edit needs a new version.
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import sys
import tempfile
import zipfile

from sdk_api import android_jar, check_sdk, compile_sdk, java_tools, read_json, require, run

ROOT = Path(__file__).resolve().parents[1]


def digest(data):
    return hashlib.sha256(data).hexdigest()


def text_digest(path):
    return digest(Path(path).read_text(encoding='utf-8').replace('\r\n', '\n').encode())


def source_digest(repo):
    root = Path(repo) / 'sdk/src/main/java'
    sources = sorted(root.rglob('*.java'))
    require(sources, 'SDK sources missing')
    value = hashlib.sha256()
    for source in sources:
        require(not source.is_symlink(), 'Linked SDK source: ' + str(source))
        # Git checkouts can have either line ending. javac receives normalized sources.
        value.update(source.relative_to(root).as_posix().encode() + b'\0')
        value.update(hashlib.sha256(source.read_text(encoding='utf-8').replace('\r\n', '\n').encode()).digest())
    return value.hexdigest()


def release_lock(repo=ROOT):
    return read_json(Path(repo) / 'sdk/sdk.lock.json')


def artifact_path(repo=ROOT):
    lock = release_lock(repo)
    return Path(repo) / 'sdk/build/releases' / ('wanban-sdk-' + lock['version'] + '.jar')


def validate_lock(repo, expected=None):
    lock = release_lock(repo)
    require(lock.get('schema') == 1 and re.fullmatch(r'[0-9]+\.[0-9]+\.[0-9]+', lock.get('version', '')),
            'Invalid SDK release lock')
    require(lock.get('apiVersion') == 1 and lock.get('minSdk') == 26, 'SDK platform contract changed')
    # An immutable per-version copy catches edits to the active lock.
    require(read_json(Path(repo) / 'sdk/releases' / lock['version'] / 'sdk.lock.json') == lock,
            'SDK release metadata changed; create a new SDK version')
    if expected is not None:
        require(read_json(expected) == lock, 'Host SDK pin differs from the selected SDK release')
    require(source_digest(repo) == lock['source_sha256'],
            'SDK sources differ from the pinned release; create a new SDK version')
    require(text_digest(Path(repo) / 'sdk/api/public-v1.json') == lock['api_sha256'],
            'SDK API baseline differs from the pinned release')
    require(text_digest(Path(__file__)) == lock['builder_sha256'],
            'SDK artifact builder differs from the pinned release')
    return lock


def jar_bytes(repo, lock, java_home=None, jar=None):
    javac, _ = java_tools(java_home)
    require(run([javac, '-version']).strip() == lock['compiler'],
            'Pinned SDK compiler required: ' + lock['compiler'])
    jar = android_jar(repo, jar)
    require(digest(jar.read_bytes()) == lock['android_jar_sha256'], 'Pinned Android compile jar changed')
    with tempfile.TemporaryDirectory(prefix='wanban-sdk-artifact-') as temp:
        work = Path(temp)
        compiled = work / 'classes'
        compile_sdk(repo, compiled, jar, javac, deterministic=True)
        out = io.BytesIO()
        with zipfile.ZipFile(out, 'w', zipfile.ZIP_STORED) as bundle:
            metadata = {'version': lock['version'], 'apiVersion': lock['apiVersion'],
                        'minSdk': lock['minSdk'], 'source_sha256': lock['source_sha256']}
            entries = {'META-INF/wanban-sdk.json': (json.dumps(metadata, sort_keys=True) + '\n').encode()}
            entries.update({p.relative_to(compiled).as_posix(): p.read_bytes()
                            for p in sorted(compiled.rglob('*.class'))})
            for name, data in sorted(entries.items()):
                info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
                info.create_system = 3
                info.external_attr = 0o100644 << 16
                bundle.writestr(info, data)
        return out.getvalue()


def build(repo=ROOT, java_home=None, jar=None, expected=None, output=None):
    repo = Path(repo)
    lock = validate_lock(repo, expected)
    check_sdk(repo, java_home, jar)
    target = Path(output) if output else artifact_path(repo)
    if target.exists():
        require(digest(target.read_bytes()) == lock['artifact_sha256'],
                'Existing SDK artifact differs from the pin: ' + str(target))
        return target
    data = jar_bytes(repo, lock, java_home, jar)
    require(digest(data) == lock['artifact_sha256'], 'Built SDK artifact differs from the pin')
    target.parent.mkdir(parents=True, exist_ok=True)
    try:
        with target.open('xb') as stream:
            stream.write(data)
    except FileExistsError:
        require(target.read_bytes() == data, 'Concurrent SDK artifact differs: ' + str(target))
    return target


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=ROOT)
    parser.add_argument('--java-home')
    parser.add_argument('--android-jar', type=Path)
    parser.add_argument('--lock', type=Path, help='Consumer lock, e.g. host tools/sdk/sdk.lock.json')
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    target = build(args.repo, args.java_home, args.android_jar, args.lock, args.output)
    print(json.dumps({'artifact': str(target), 'sha256': digest(target.read_bytes()),
                      'version': release_lock(args.repo)['version']}))


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as error:
        print('[sdk-artifact] ERROR: ' + str(error), file=sys.stderr)
        sys.exit(1)
