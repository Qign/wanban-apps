"""Check engineering/distribution separation and repository image references."""
import argparse
import json
from pathlib import Path, PurePosixPath


def check(repo):
    repo = Path(repo).resolve()
    errors = []
    modules = sorted((repo / 'src/apps').glob('*/manifest.json'))
    if not modules:
        errors.append('No engineering manifests under src/apps/')
    for pattern in ('*/manifest.json', '*/build.gradle.kts'):
        for path in (repo / 'apps').glob(pattern):
            errors.append('Engineering file in distribution directory: ' + path.relative_to(repo).as_posix())
    for path in [*modules, repo / 'sources/apps/index.json']:
        if not path.is_file():
            if path.name != 'webapps.json': errors.append('Missing ' + str(path))
            continue
        data = json.loads(path.read_text(encoding='utf-8-sig'))
        for row in data.get('items', []):
            for field in ('icon', 'cover', 'screenshots'):
                values = row.get(field, []) if field == 'screenshots' else [row.get(field)]
                for value in values:
                    if not value or value.startswith(('https://', 'http://')): continue
                    pure = PurePosixPath(value)
                    target = (repo / value).resolve()
                    if (pure.is_absolute() or '..' in pure.parts or ':' in value or '\\' in value
                            or not target.is_relative_to(repo)):
                        errors.append('Unsafe image reference: ' + value)
                    elif value.startswith(('apps/', 'src/apps/')):
                        errors.append('Image belongs in covers/ rather than engineering/packages: ' + value)
                    elif not target.is_file():
                        errors.append('Missing image: ' + value)
        if path.parent.parent == repo / 'src/apps':
            config = path.with_name('dev.json')
            if config.is_file():
                for item in json.loads(config.read_text(encoding='utf-8-sig')).get('checks', []):
                    for source in item.get('sources', []):
                        target = (repo / source).resolve()
                        if not target.is_relative_to(repo) or not target.is_file():
                            errors.append('Missing/unsafe check source: ' + source)
    return {'modules': len(modules), 'errors': errors}


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--repo', type=Path, default=Path(__file__).resolve().parents[1])
    args = parser.parse_args()
    result = check(args.repo)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    raise SystemExit(bool(result['errors']))
