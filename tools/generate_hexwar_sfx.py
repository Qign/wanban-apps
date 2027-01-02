"""Original nonmusical, noise-based UI/impact effects. No third-party samples."""
import math
from pathlib import Path
import random
import struct
import wave

ROOT=Path(__file__).resolve().parents[1]/'src/apps/hexwar/src/main/assets/audio'
ROOT.mkdir(parents=True,exist_ok=True)
SPECS={
    'select.wav':(.045,.21,.30), 'move.wav':(.13,.20,.06),
    'hit.wav':(.16,.46,.16), 'deny.wav':(.09,.22,.025),
    'turn.wav':(.18,.22,.045), 'win.wav':(.28,.27,.11),
    'lose.wav':(.23,.22,.025),
}
for seed,(name,(duration,gain,smoothing)) in enumerate(SPECS.items()):
    rng=random.Random(420+seed);samples=[];low=0.;rate=22050
    for i in range(int(rate*duration)):
        t=i/rate;progress=t/duration
        noise=rng.uniform(-1,1);low+=smoothing*(noise-low)
        envelope=min(1,t/.004)*math.exp(-progress*(4 if name=='hit.wav' else 6))
        # A short broadband transient and filtered air/rustle; never a pitched phrase.
        sample=(low*2.2+noise*(.4 if name in ('hit.wav','select.wav') else .08))*gain*envelope
        samples.append(max(-32767,min(32767,int(sample*32767))))
    with wave.open(str(ROOT/name),'wb') as out:
        out.setnchannels(1);out.setsampwidth(2);out.setframerate(rate);out.writeframes(struct.pack('<'+'h'*len(samples),*samples))
    print(name,(ROOT/name).stat().st_size)
