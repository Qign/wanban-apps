"""Generate legacy URLs from canonical sources and the Etching runtime asset."""
import argparse
import json
from pathlib import Path

APP_INDEX = 'sources/apps/index.json'
APP_NEWS = 'sources/apps/news.json'
ETCHING_LIBRARY = 'src/apps/etching/src/main/assets/templates-v1.json'
MAPPINGS = {
    APP_INDEX: 'index.json',
    'sources/apps/webapps.json': 'webapps.json',
    APP_NEWS: 'app-news.json',
    'sources/fc/all.json': 'fc-rom.json',
    'sources/fc/curated.json': 'fc-rom1.json',
    'sources/live/config.json': 'live-probe.json',
    'sources/live/webview.m3u': 'webview.m3u',
    'sources/plugins/index.json': 'plugins.json',
    # Published WBA fetches this exact URL; this is data, not an old engineering tree.
    ETCHING_LIBRARY: 'apps/etching/src/main/assets/templates-v1.json',
}


def source_path(repo, legacy):
    for source, target in MAPPINGS.items():
        if target == legacy:
            return Path(repo) / source
    raise ValueError(f'Unknown legacy source: {legacy}')


def pairs(repo, only=None):
    repo = Path(repo)
    selected = only if only is not None else [*MAPPINGS, "music"]
    unknown = set(selected) - set(MAPPINGS) - {"music"}
    if unknown:
        raise ValueError(f'Unknown source selection: {sorted(unknown)}')
    result = [(repo / source, repo / MAPPINGS[source]) for source in selected if source != "music"]
    if "music" in selected:
        shelves = repo / 'sources/music/shelves'
        index = json.loads((shelves / 'index.json').read_text(encoding='utf-8-sig'))
        names = ['index'] + [row['shelf'] for row in index['shelves']]
        if len(names) != len(set(names)) or any(
                not name or '/' in name or chr(92) in name or ':' in name or name in ('.', '..') for name in names):
            raise ValueError('Unsafe or duplicate music shelf name')
        result.extend((shelves / (name + '.json'), repo / 'music/shelves' / (name + '.json'))
                      for name in names)
        if {p.name for p in shelves.glob('*.json')} != {name + '.json' for name in names}:
            raise ValueError('Music index and source file set differ')
    return result


def sync(repo, only=None, check=False):
    # Read and validate every input before touching any compatibility outlet.
    payloads = []
    for source, target in pairs(repo, only):
        data = source.read_bytes()
        if source.suffix == '.json':
            json.loads(data.decode('utf-8-sig'))
        elif not data.decode('utf-8-sig').lstrip().startswith('#EXTM3U'):
            raise ValueError(f'Invalid M3U: {source}')
        payloads.append((target, data))
    changed = []
    for target, data in payloads:
        if not target.is_file() or target.read_bytes() != data:
            changed.append(target.relative_to(repo).as_posix())
            if not check:
                target.parent.mkdir(parents=True, exist_ok=True)
                pending = target.with_suffix(target.suffix + '.pending')
                pending.write_bytes(data)
                pending.replace(target)
    return changed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument('--check', action='store_true', help='Read-only; fail if any outlet differs')
    args = parser.parse_args()
    changed = sync(args.repo, check=args.check)
    print(('Drift: ' if args.check else 'Generated: ') + (', '.join(changed) or 'all outlets match'))
    return 1 if args.check and changed else 0


if __name__ == '__main__':
    raise SystemExit(main())
