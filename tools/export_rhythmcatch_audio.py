#!/usr/bin/env python3
"""Render the authorized local Rhythm Catch H5 tones into offline PCM effects.

No external audio or new musical material is used. Frequencies, event chords,
slides, volumes and cue offsets below come from rhythm_tv.html (0.4.0.3).
Run again to verify/reproduce the 0.1.2 asset bank.
"""
from __future__ import annotations
import argparse
from array import array
import hashlib
import json
import math
from pathlib import Path
import sys
import wave

ROOT = Path(__file__).resolve().parents[1]
RATE = 32000


def tone(freq, duration, kind, volume, slide=None, offset=0.0):
    return dict(frequency=freq, duration=duration, waveform=kind, volume=volume,
                slideTo=slide, offset=offset)


def bank():
    sounds = {f'catch-{i:02d}.wav': [tone(440 * 2 ** (i / 12), .085, 'triangle', .09)]
              for i in range(12)}
    sounds.update({
        'start.wav': [tone(523.25, .12, 'triangle', .11), tone(783.99, .16, 'triangle', .11, offset=.1)],
        'end.wav': [tone(392, .22, 'triangle', .11), tone(329.63, .22, 'triangle', .11, offset=.19),
                    tone(261.63, .38, 'triangle', .11, offset=.38)],
        'spawn.wav': [tone(196, .045, 'sine', .028)],
        'gold.wav': [tone(659.25, .16, 'triangle', .13), tone(987.77, .22, 'triangle', .09)],
        'bomb.wav': [tone(140, .32, 'sawtooth', .17, 45)],
        'lightning.wav': [tone(880, .10, 'square', .10, 1320), tone(1320, .16, 'square', .07)],
        'ice.wav': [tone(1200, .10, 'sine', .10, 600)],
        'rainbow.wav': [tone(523.25, .10, 'triangle', .10), tone(659.25, .10, 'triangle', .10),
                        tone(783.99, .14, 'triangle', .10)],
        'blackhole.wav': [tone(180, .30, 'sine', .12, 720)],
        'combo10.wav': [tone(880, .18, 'triangle', .12)],
        'combo20.wav': [tone(1046.5, .22, 'triangle', .13)],
        'combo30.wav': [tone(1318.5, .26, 'triangle', .14)],
        'magnet.wav': [tone(300, .28, 'sine', .11, 900)],
        'shock.wav': [tone(220, .35, 'sawtooth', .15, 880), tone(880, .30, 'triangle', .12)],
    })
    return sounds


def render(tones):
    samples = [0.0] * math.ceil((max(t['offset'] + t['duration'] for t in tones) + .03) * RATE)
    for tone_data in tones:
        f, dur, kind, volume, slide, offset = (tone_data[k] for k in
                ('frequency', 'duration', 'waveform', 'volume', 'slideTo', 'offset'))
        # Like Web Audio, use band limited oscillators to suppress high aliases.
        harmonics = min(80, int(RATE * .45 / max(f, slide or f)))
        if kind == 'sine': partials = [(1, 1.0)]
        elif kind == 'triangle':
            partials = [(n, 8 / math.pi ** 2 * (-1) ** ((n - 1) // 2) / n ** 2)
                        for n in range(1, harmonics + 1, 2)]
        elif kind == 'square':
            partials = [(n, 4 / math.pi / n) for n in range(1, harmonics + 1, 2)]
        elif kind == 'sawtooth':
            partials = [(n, 2 / math.pi * (-1) ** (n + 1) / n) for n in range(1, harmonics + 1)]
        else: raise ValueError(kind)
        start = round(offset * RATE)
        slide_log = math.log(slide / f) / dur if slide else 0
        for i in range(math.ceil((dur + .03) * RATE)):
            t = i / RATE
            if slide_log:
                cycles = f * math.expm1(slide_log * min(t, dur)) / slide_log
                if t > dur: cycles += slide * (t - dur)
            else: cycles = f * t
            phase = 2 * math.pi * cycles
            amplitude = sum(coef * math.sin(n * phase) for n, coef in partials)
            if t < .012: gain = .0001 * (volume / .0001) ** (t / .012)
            elif t < dur: gain = volume * (.0001 / volume) ** ((t - .012) / (dur - .012))
            else: gain = .0001 * max(0, min(1, (dur + .03 - t) / .005))
            if start + i < len(samples): samples[start + i] += amplitude * gain
    assert max(abs(x) for x in samples) < 1, 'Clipped mix'
    pcm = array('h', (round(x * 32767) for x in samples))
    if sys.byteorder != 'little': pcm.byteswap()
    return pcm.tobytes()


def save_wave(path, pcm):
    with wave.open(str(path), 'wb') as out:
        out.setnchannels(1); out.setsampwidth(2); out.setframerate(RATE); out.writeframes(pcm)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, default=Path('D:/AI/wanban-tv/app/src/main/assets/webgame/rhythm_tv.html'))
    parser.add_argument('--preview', type=Path)
    args = parser.parse_args()
    source = args.source.read_text(encoding='utf-8')
    assert '440 * Math.pow(2, (combo % 12) / 12)' in source
    assert 'exponentialRampToValueAtTime' in source
    assert 'playTone(220, 0.35' in source
    dest = ROOT / 'src/apps/rhythmcatch/src/main/assets/audio'
    dest.mkdir(parents=True, exist_ok=True)
    rows = {}
    preview = bytearray()
    for name, tones in bank().items():
        pcm = render(tones)
        save_wave(dest / name, pcm)
        data = (dest / name).read_bytes()
        rows[name] = dict(tones=tones, bytes=len(data), sha256=hashlib.sha256(data).hexdigest())
        preview.extend(pcm); preview.extend(bytes(round(RATE * .16) * 2))
    metadata = dict(version='0.1.2', source='wanban-tv:app/src/main/assets/webgame/rhythm_tv.html',
                    sourceVersion='0.4.0.3', sourceSha256=hashlib.sha256(args.source.read_bytes()).hexdigest(),
                    sampleRate=RATE, channels=1, pcmBits=16,
                    note='H5 event parameters retained; PCM rendering approximates Web Audio timbre.',
                    samples=rows)
    (ROOT / 'src/apps/rhythmcatch/audio-source.json').write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + chr(10), encoding='utf-8')
    if args.preview:
        args.preview.parent.mkdir(parents=True, exist_ok=True)
        assert not args.preview.exists(), 'Preview exists; choose a new version'
        save_wave(args.preview, preview)
    print(f'Exported {len(rows)} H5 effects; {sum(x["bytes"] for x in rows.values())} PCM bytes')


if __name__ == '__main__': main()
