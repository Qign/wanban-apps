"""Publish an already checked candidate from an isolated Git checkout."""
import datetime as dt
from pathlib import Path
import json
import urllib.parse
import urllib.request
import uuid
from source_catalog import source_path, sync, APP_INDEX, APP_NEWS

from app_pipeline import (require, read, write, digest, inside, files, copy_inputs,
                          load_module, entry_at, catalog_row, next_version,
                          command, step, save, verify_candidate, validate_bundle)


def git(repo, *args):
    return command(['git', *args], repo)


def remote_catalog(repo, local):
    checkout = repo / 'build/app-tool/catalog' / uuid.uuid4().hex
    checkout.mkdir(parents=True)
    git(checkout, 'init')
    git(checkout, 'remote', 'add', 'origin', git(repo, 'remote', 'get-url', 'origin'))
    git(checkout, 'fetch', '--depth=1', 'origin', local.get('branch', 'main'))
    index = json.loads(git(checkout, 'show', 'FETCH_HEAD:' + APP_INDEX))
    require(index == json.loads(git(checkout, 'show', 'FETCH_HEAD:index.json')),
            'Remote source outlets differ; finish the sources migration first')
    require(index.get('version') == 2, 'Remote catalog must be v2')
    return index


def fetch_public(base, relative):
    require(base.startswith(('https://', 'http://')), 'public_base must be HTTP(S)')
    inside(Path.cwd(), relative)
    url = base.rstrip('/') + '/' + urllib.parse.quote(relative, safe='/')
    request = urllib.request.Request(url, headers={'Cache-Control': 'no-cache'})
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read()


def public_package(state):
    base = state['public_base']; payload = fetch_public(base, APP_INDEX)
    require(payload == fetch_public(base, 'index.json'), 'Public catalog outlets differ')
    index = json.loads(payload)
    row = catalog_row(index, state['entry']['id'])
    require(row == state['published_row'], 'Public catalog does not match candidate; retry this run later')
    payload = fetch_public(base, index.get('base', 'apps/').rstrip('/') + '/' + row['file'])
    require(len(payload) == state['package_bytes'] and digest(payload) == state['package_sha256'],
            'Public WBA differs')
    for field in ('icon', 'cover'):
        relative = state['entry'].get(field)
        if relative and not relative.startswith(('https://', 'http://')):
            require(digest(fetch_public(base, relative)) == state['inputs'][relative], 'Public image differs')


def prepare(state):
    stage = Path(state['run']) / 'stage'; repo = Path(state['repo'])
    # If a preparation was interrupted before its commit was recorded, retain it
    # and prepare a new checkout. No public push has occurred at this stage.
    revision = 1
    while (Path(state['run']) / f'publish-r{revision}').exists():
        revision += 1
    checkout = Path(state['run']) / f'publish-r{revision}'; checkout.mkdir()
    git(checkout, 'init'); git(checkout, 'remote', 'add', 'origin', state['remote'])
    for key in ('user.name', 'user.email'):
        git(checkout, 'config', key, git(repo, 'config', key))
    git(checkout, 'fetch', 'origin', state['branch'])
    git(checkout, 'checkout', '--detach', 'FETCH_HEAD')
    baseline = git(checkout, 'rev-parse', 'HEAD')
    index = read(source_path(checkout, 'index.json'))
    require(not sync(checkout, only=[APP_INDEX], check=True), 'Remote catalog outlets differ')
    row = catalog_row(index, state['entry']['id'])
    require(state['entry']['version'] == next_version(row), 'Remote version advanced; rebuild against current channel')
    require(index.get('base', 'apps/') == 'apps/', 'This tool currently publishes base=apps/ only')
    # The source SDK and shared build configuration must already be published.
    # Git's Windows checkout can change LF to CRLF. Compare text content across
    # checkouts, while candidate snapshot integrity continues to use exact bytes.
    def shared_inputs(root, relative):
        result = {}
        for path in files(root, relative):
            payload = inside(root, path).read_bytes()
            if Path(path).suffix in {'.java', '.kts', '.properties', '.xml', '.txt', '.md', '.json'}:
                payload = payload.replace(b'\r\n', b'\n')
            result[path] = digest(payload)
        return result
    for relative in ('sdk', 'build.gradle.kts', 'gradle.properties'):
        require(shared_inputs(checkout, relative) == shared_inputs(stage, relative),
                f'Candidate depends on unpublished shared input: {relative}')
    require(not (checkout / f"apps/{state['module']}/manifest.json").exists(),
            'Remote engineering directories are not migrated; publish the directory migration first')
    prefix = f"src/apps/{state['module']}"
    before = files(checkout, prefix) if (checkout / prefix).exists() else {}
    after = files(stage, prefix)
    require(not (set(before) - set(after)),
            'Source deletion relative to remote needs an explicit migration; this tool only adds/updates files')
    selected = dict(after)
    for path in state['inputs']:
        if path.startswith('tools/') or path in [state['entry'].get('icon'), state['entry'].get('cover')]:
            selected[path] = digest(inside(stage, path).read_bytes())
    copy_inputs(stage, checkout, selected)
    settings = checkout / 'settings.gradle.kts'
    text = settings.read_text(encoding='utf-8')
    if f'":apps:{state["module"]}"' not in text:
        text += f'\ninclude(":apps:{state["module"]}")\n'
    mapping = f'project(":apps:{state["module"]}").projectDir = file("src/apps/{state["module"]}")'
    if mapping not in text:
        text += '\n' + mapping + '\n'
    if text != settings.read_text(encoding='utf-8'):
        settings.write_text(text, encoding='utf-8')
        selected['settings.gradle.kts'] = digest(settings.read_bytes())
    ignore = checkout / '.gitignore'
    ignored = ignore.read_text(encoding='utf-8') if ignore.exists() else ''
    if 'tools/app.local.json' not in ignored.splitlines():
        ignore.write_text(ignored.rstrip() + '\n' + 'tools/app.local.json' + '\n', encoding='utf-8')
        selected['.gitignore'] = digest(ignore.read_bytes())
    package_relative = f'apps/{state["entry"]["id"]}/{state["entry"]["version"]}.wba'
    target = inside(checkout, package_relative)
    require(not target.exists(), 'Remote version file already exists')
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(Path(state['package']).read_bytes())
    pack = load_module('publish_pack', stage / 'tools/pack.py'); pack.ROOT = checkout
    pack.update_index(state['entry'], target, index.get('repo', pack.RAW_BASE_DEFAULT),
                      index.get('base', 'apps/'), index.get('proxy', ''))
    # pack.py also normalizes legacy fields in unrelated rows. The unified
    # app-only publisher preserves every other row and top-level extension.
    row = catalog_row(read(source_path(checkout, 'index.json')), state['entry']['id'])
    retained = [old for old in index['items'] if old['id'] != state['entry']['id']]
    write(source_path(checkout, 'index.json'), {**index, 'items': sorted([*retained, row], key=lambda item: item['id'])})
    sync(checkout, only=[APP_INDEX])
    validate_bundle(checkout, state['module'], target, pack)
    state['published_row'] = catalog_row(read(source_path(checkout, 'index.json')), state['entry']['id'])
    # Stage exact paths. Other games and the user's working Git index stay untouched.
    git(checkout, 'add', '--', *sorted(selected), package_relative, APP_INDEX, 'index.json')
    git(checkout, 'commit', '-m', f"Release {state['entry']['id']} {state['entry']['version']}")
    state['publish_checkout'] = str(checkout)
    state['release_baseline'] = baseline
    state['release_commit'] = git(checkout, 'rev-parse', 'HEAD')
    save(state)


def push_commit(state, kind):
    checkout = Path(state['publish_checkout']); commit = state[kind + '_commit']
    git(checkout, 'fetch', 'origin', state['branch'])
    # If a push succeeded but its response/state write was interrupted, recognize
    # the remote descendant instead of trying to push an older commit over it.
    remote = git(checkout, 'rev-parse', 'FETCH_HEAD')
    result = command(['git', 'rev-list', remote], checkout).splitlines()
    if commit in result:
        return
    git(checkout, 'push', 'origin', f'{commit}:refs/heads/{state["branch"]}')


def prepare_news(state):
    checkout = Path(state['publish_checkout']); stage = Path(state['run']) / 'stage'
    git(checkout, 'fetch', 'origin', state['branch'])
    git(checkout, 'merge', '--ff-only', 'FETCH_HEAD')
    require(catalog_row(read(source_path(checkout, 'index.json')), state['entry']['id']) == state['published_row'],
            'Channel advanced before news; do not publish stale feed')
    tool = load_module('publish_news', stage / 'tools/app_news.py')
    path = source_path(checkout, 'app-news.json')
    require(path.exists() or not (checkout / 'app-news.json').exists(),
            'Missing canonical news; finish source migration first')
    require(not path.exists() or not sync(checkout, only=[APP_NEWS], check=True),
            'Remote news outlets differ')
    feed = read(path) if path.exists() else {'schemaVersion': 1, 'items': []}
    result = tool.update(feed, read(source_path(checkout, 'index.json')), state['entry']['id'],
                         state['summary'], state['published_at'])
    write(path, result)
    sync(checkout, only=[APP_NEWS])
    state['news_row'] = next(r for r in result['items'] if r['id'] == state['entry']['id'])
    git(checkout, 'add', '--', APP_NEWS, 'app-news.json')
    if git(checkout, 'diff', '--cached', '--name-only'):
        git(checkout, 'commit', '-m', f"News {state['entry']['id']} {state['entry']['version']}")
    state['news_commit'] = git(checkout, 'rev-parse', 'HEAD')
    save(state)


def publish_candidate(state, local, summary, warning_reason=None):
    verify_candidate(state)
    require(summary and summary.strip() and len(summary.strip()) <= 200,
            'Publish requires a 1-200 character summary')
    warning_reason = warning_reason or state.get('warning_reason')
    require(not state['warnings'] or (warning_reason and warning_reason.strip()),
            'Resolve candidate warnings or document --warning-reason')
    if state.get('summary'):
        require(state['summary'] == summary.strip(), 'Resume must use the original summary')
    state['summary'] = summary.strip()
    state['warning_reason'] = warning_reason
    stage = Path(state['run']) / 'stage'; repo = Path(state['repo'])
    state.setdefault('remote', git(repo, 'remote', 'get-url', 'origin'))
    state.setdefault('branch', local.get('branch', 'main'))
    state.setdefault('public_base', local.get('public_base') or read(source_path(stage, 'index.json'))['repo'])
    save(state)
    step(state, 'prepare_publish', lambda: prepare(state))
    step(state, 'push_release', lambda: push_commit(state, 'release'))

    def verify_public():
        public_package(state)
        # Record the first successful public verification, never reset on retry.
        state.setdefault('published_at', dt.datetime.now(dt.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'))
        save(state)

    step(state, 'verify_public_package', verify_public)
    step(state, 'prepare_news', lambda: prepare_news(state))
    step(state, 'push_news', lambda: push_commit(state, 'news'))

    def verify_news():
        public_package(state)
        payload = fetch_public(state['public_base'], APP_NEWS)
        require(payload == fetch_public(state['public_base'], 'app-news.json'), 'Public news outlets differ')
        feed = json.loads(payload)
        rows = [r for r in feed['items'] if r['id'] == state['entry']['id']]
        require(rows == [state['news_row']], 'Public news differs; retry this run later')

    step(state, 'verify_public_news', verify_news)
    state['published'] = True
    save(state)
