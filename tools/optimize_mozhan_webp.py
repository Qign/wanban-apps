#!/usr/bin/env python3
"""Archive Mozhan PNG originals and verify lossless WebP before installation."""
from __future__ import annotations

import argparse
import hashlib
import json
import shutil
import struct
import subprocess
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
NAMES = ('brush', 'cards', 'eclipse', 'field', 'night', 'title', 'troops')


def preserve(path: Path, data: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        if path.read_bytes() != data:
            raise RuntimeError(f'Refusing to overwrite different content: {path}')
    else:
        path.write_bytes(data)


def rgba(ffmpeg: str, path: Path) -> bytes:
    return subprocess.run(
        [ffmpeg, '-v', 'error', '-i', str(path), '-frames:v', '1',
         '-f', 'rawvideo', '-pix_fmt', 'rgba', 'pipe:1'],
        check=True, capture_output=True,
    ).stdout


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--archive', required=True, type=Path)
    parser.add_argument('--install', action='store_true')
    args = parser.parse_args()
    ffmpeg = shutil.which('ffmpeg')
    if not ffmpeg:
        raise RuntimeError('ffmpeg with the libwebp encoder is required')
    assets = ROOT / 'src/apps/zizhenmozhan/src/main/assets'
    rows = []
    for name in NAMES:
        original = args.archive / 'originals-png-v0.4.0' / f'{name}.png'
        source = assets / f'{name}.png'
        if source.exists():
            preserve(original, source.read_bytes())
        png = original.read_bytes()
        width, height = struct.unpack('>II', png[16:24])
        dest = args.archive / f'{name}.webp'
        if not dest.exists():
            subprocess.run(
                [ffmpeg, '-v', 'error', '-n', '-i', str(original),
                 '-c:v', 'libwebp', '-lossless', '1', '-compression_level', '6',
                 '-quality', '100', '-pix_fmt', 'bgra', '-frames:v', '1', str(dest)],
                check=True,
            )
        before, after = rgba(ffmpeg, original), rgba(ffmpeg, dest)
        if len(before) != len(after) or len(before) != width * height * 4:
            raise RuntimeError(f'{name}: decoded dimensions differ')
        alpha_changes = 0
        visible_changes = 0
        hidden_changes = 0
        if before != after:
            for i in range(0, len(before), 4):
                alpha_changes += before[i + 3] != after[i + 3]
                if before[i:i + 3] != after[i:i + 3]:
                    if before[i + 3] or after[i + 3]:
                        visible_changes += 1
                    else:
                        hidden_changes += 1
        if alpha_changes or visible_changes:
            raise RuntimeError(f'{name}: visible pixels or alpha changed')
        webp = dest.read_bytes()
        if len(zlib.compress(webp)) >= len(zlib.compress(png)):
            raise RuntimeError(f'{name}: WebP does not reduce compressed package size')
        row = {
            'name': name, 'width': width, 'height': height,
            'png_bytes': len(png), 'webp_bytes': len(webp),
            'png_sha256': hashlib.sha256(png).hexdigest(),
            'webp_sha256': hashlib.sha256(webp).hexdigest(),
            'alpha_changed_pixels': alpha_changes,
            'visible_rgb_changed_pixels': visible_changes,
            'fully_transparent_rgb_changed_pixels': hidden_changes,
            'decoded_rgba_identical': before == after,
        }
        rows.append(row)
        print(json.dumps(row), flush=True)
    report = {
        'app': 'tv.wanban.zizhenmozhan', 'version': '0.4.1',
        'encoding': 'libwebp lossless, compression_level=6, quality=100, bgra',
        'png_bytes': sum(x['png_bytes'] for x in rows),
        'webp_bytes': sum(x['webp_bytes'] for x in rows),
        'assets': rows,
    }
    report_data = (json.dumps(report, ensure_ascii=False, indent=2) + chr(10)).encode('utf-8')
    report_path = args.archive / '字阵墨战-无损WebP验证-v0.4.1.json'
    revision = 2
    while report_path.exists() and report_path.read_bytes() != report_data:
        report_path = args.archive / f'字阵墨战-无损WebP验证-v0.4.1-报告v{revision}.json'
        revision += 1
    preserve(report_path, report_data)
    if args.install:
        # All seven assets pass before changing any runtime resource.
        for name in NAMES:
            preserve(assets / f'{name}.webp', (args.archive / f'{name}.webp').read_bytes())
        for name in NAMES:
            (assets / f'{name}.png').unlink(missing_ok=True)
    print(json.dumps({'png_bytes': report['png_bytes'],
                      'webp_bytes': report['webp_bytes'], 'installed': args.install}))


if __name__ == '__main__':
    main()
