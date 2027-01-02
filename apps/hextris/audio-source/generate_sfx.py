"""Original non-musical UI/impact noise effects. Python standard library only.
No melodies, sampled recordings, or third-party material. Reproducible seed per event.
"""
from pathlib import Path
import hashlib
import json
import math
import random
import struct
import wave

ROOT = Path(__file__).resolve().parents[1]
RATE = 22050
EVENTS = {
    'rotate': (0.055, 0.22, 0.25), 'land': (0.095, 0.34, 0.06),
    'clear': (0.16, 0.25, 0.65), 'chain': (0.22, 0.29, 0.85),
    'start': (0.13, 0.22, 0.40), 'gameover': (0.24, 0.28, 0.035),
    'menu': (0.065, 0.18, 0.15),
}

def main():
    out = ROOT / 'src/main/assets/audio'
    out.mkdir(parents=True, exist_ok=True)
    rows = []
    for seed, (name, (seconds, level, cutoff)) in enumerate(EVENTS.items(), 701):
        rng = random.Random(seed)
        previous = 0.0
        samples = []
        count = int(RATE * seconds)
        for i in range(count):
            t = i / count
            previous += cutoff * (rng.uniform(-1, 1) - previous)
            envelope = min(1.0, i / 30) * (1 - t) ** 2 * math.exp(-3 * t)
            samples.append(int(max(-1, min(1, previous * envelope * level)) * 32767))
        payload = struct.pack('<' + 'h' * count, *samples)
        target = out / (name + '.wav')
        with wave.open(str(target), 'wb') as audio:
            audio.setnchannels(1); audio.setsampwidth(2); audio.setframerate(RATE)
            audio.writeframes(payload)
        rows.append({'file': target.name, 'seconds': count / RATE, 'pcmBytes': len(payload),
                     'sha256': hashlib.sha256(target.read_bytes()).hexdigest()})
    (ROOT / 'audio-source/sfx-v1.json').write_text(json.dumps({
        'source': 'Original seeded noise transients; no music or external samples',
        'rate': RATE, 'channels': 1, 'bits': 16, 'events': rows
    }, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

if __name__ == '__main__':
    main()
