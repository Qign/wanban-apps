#!/usr/bin/env python3
"""Check catalog metadata locally, or refresh curated UUIDs via Radio Browser.

Never requests station streams, homepages, recordings or audio files.
Default is read-only. --refresh changes JSON metadata and needs review before push.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import json
from pathlib import Path
import urllib.request
from urllib.parse import urlsplit

from source_catalog import sync

REPO = Path(__file__).resolve().parents[1]
ROOT = REPO / 'sources/music/shelves'
FIELDS = ('url_resolved', 'codec', 'bitrate', 'language', 'homepage',
          'lastcheckok', 'lastchecktime_iso8601')


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def check(index, shelves):
    names = set()
    total = 0
    for row in index['shelves']:
        name = row['shelf']
        assert name and name not in names and '/' not in name and '\\' not in name, name
        names.add(name)
        shelf = shelves[name]
        assert shelf['shelf'] == name
        assert row['count'] == shelf['count'] == len(shelf['stations']) > 0, name
        urls, uuids = set(), set()
        for station in shelf['stations']:
            url, uid = station['url_resolved'], station['stationuuid']
            assert station['name'].strip() and urlsplit(url).scheme in ('https', 'http'), station
            assert urlsplit(url).hostname and not urlsplit(url).username, station
            assert station['codec'] in ('MP3', 'AAC', 'AAC+') and station['lastcheckok'] == 1, station
            assert url not in urls and uid not in uuids, (name, station['name'])
            urls.add(url)
            uuids.add(uid)
            total += 1
    return total


def refresh_station(station):
    uid = station['stationuuid']
    assert len(uid) == 36 and all(c in '0123456789abcdef-' for c in uid.lower())
    url = 'https://de1.api.radio-browser.info/json/stations/byuuid/' + uid
    req = urllib.request.Request(url, headers={'User-Agent': 'WanbanTV-catalog-maintenance/1.0'})
    with urllib.request.urlopen(req, timeout=25) as response:
        rows = json.load(response)
    assert len(rows) == 1 and rows[0]['stationuuid'] == uid, uid
    result = dict(station)
    result.update({k: rows[0].get(k, '') for k in FIELDS})
    return result


def write(path, data):
    temp = path.with_suffix('.json.tmp')
    temp.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    temp.replace(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--refresh', action='store_true', help='Refresh metadata of curated UUIDs (no audio requests)')
    args = parser.parse_args()
    index = read(ROOT / 'index.json')
    shelves = {row['shelf']: read(ROOT / (row['shelf'] + '.json')) for row in index['shelves']}
    check(index, shelves)
    if args.refresh:
        # Validate the entire proposed set before writing anything. Failed checks
        # retain the current selection; replacing/removing a station is editorial.
        with ThreadPoolExecutor(max_workers=4) as pool:
            for shelf in shelves.values():
                shelf['stations'] = list(pool.map(refresh_station, shelf['stations']))
        check(index, shelves)
        now = datetime.now(timezone.utc)
        index['version'], index['generated'] = now.strftime('%Y%m%d%H%M%S'), now.strftime('%Y-%m-%d')
        for name, shelf in shelves.items():
            write(ROOT / (name + '.json'), shelf)
        write(ROOT / 'index.json', index)
        sync(REPO, only=["music"])
    print(f"catalog: {len(shelves)} shelves, {check(index, shelves)} entries; metadata only")


if __name__ == '__main__':
    main()
