#!/usr/bin/env python3
"""Check, build and publish one DEX app without changing the working catalog."""
import argparse
from pathlib import Path
import sys
import zipfile

import app_pipeline as pipeline


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument('--local-config', type=Path)
    commands = parser.add_subparsers(dest='action', required=True)
    for name in ('check', 'build', 'publish'):
        child = commands.add_parser(name)
        child.add_argument('module')
        if name != 'check':
            child.add_argument('--version', help='Defaults to channel patch + 1; first release 0.1.0')
            child.add_argument('--release-notes')
            child.add_argument('--online', action='store_true', help='Allow Gradle dependency downloads')
        if name == 'publish':
            child.add_argument('--run', type=Path, help='Existing state.json; reuse/resume this exact candidate')
            child.add_argument('--summary', required=True)
            child.add_argument('--warning-reason', help='Explain remaining candidate warnings in the release record')
    args = parser.parse_args(argv)
    repo = args.repo.resolve()
    config = args.local_config or repo / 'tools/app.local.json'
    local = pipeline.read(config) if config.is_file() else {}
    if getattr(args, 'run', None):
        pipeline.require(not args.version and not args.release_notes,
                         'An existing candidate is immutable; build a new run to change it')
        state = pipeline.read(args.run)
        pipeline.require(state['module'] == args.module and Path(state['repo']).resolve() == repo,
                         'Candidate belongs to a different module/repository')
    else:
        catalog = None
        if args.action == 'publish':
            from app_publish import remote_catalog
            catalog = remote_catalog(repo, local)
        state = pipeline.snapshot(repo, args.module, local, args.action != 'check',
                                  getattr(args, 'version', None), getattr(args, 'release_notes', None), catalog)
        pipeline.step(state, 'check', lambda: pipeline.check_candidate(state, local))
        if args.action != 'check':
            pipeline.step(state, 'build', lambda: pipeline.build_candidate(state, local, args.online))
    if args.action == 'publish':
        from app_publish import publish_candidate
        publish_candidate(state, local, args.summary, args.warning_reason)
    for warning in state['warnings']:
        print('[app] WARNING ' + warning)
    print('[app] state: ' + str(Path(state['run']) / 'state.json'))
    if state.get('formal_package'):
        print('[app] package: ' + state['formal_package'])
    print('[app] published: ' + str(state['published']).lower())
    return 0


if __name__ == '__main__':
    try:
        sys.exit(main())
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as exc:
        print('[app] ERROR: ' + str(exc), file=sys.stderr)
        sys.exit(1)
