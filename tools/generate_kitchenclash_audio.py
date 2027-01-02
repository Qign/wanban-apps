"""Original non-musical Foley-like effects; no recordings or music samples."""
import json
import math
from pathlib import Path
import random
import struct
import wave
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'src/apps/kitchenclash/src/main/assets/audio'
OUT.mkdir(parents=True,exist_ok=True)
RATE=22050
def make(name,seconds,kind,seed):
    rng=random.Random(seed);values=[];previous=0.0
    for i in range(int(RATE*seconds)):
        t=i/RATE;u=t/seconds;noise=rng.uniform(-1,1);previous=previous*0.82+noise*0.18
        if kind==0:
            value=previous*math.sin(math.pi*u)**1.2*2.2+math.sin(2*math.pi*(670*t-700*t*t))*math.exp(-28*t)*0.12
        elif kind==1:
            value=noise*math.exp(-20*t)*0.46
            for j,f in enumerate((1337,2171,3061,4297)):
                value+=math.sin(2*math.pi*f*t)*math.exp(-(15+j*5)*t)*0.12
            if t>0.07:value+=noise*math.exp(-40*(t-0.07))*0.15
        elif kind==2:
            value=previous*math.exp(-30*t)*1.5+math.sin(2*math.pi*153*t)*math.exp(-32*t)*0.28
        else:
            value=previous*math.exp(-16*t)*1.2
            for f in (791,1349,2203):value+=math.sin(2*math.pi*f*t)*math.exp(-22*t)*0.16
        value*=min(1,t/0.003)*min(1,(seconds-t)/0.015)
        values.append(max(-0.94,min(0.94,value)))
    with wave.open(str(OUT/name),'wb') as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h',int(v*26000)) for v in values))
    return {'file':name,'seconds':seconds,'bytes':(OUT/name).stat().st_size}
files=[make('pan_throw.wav',0.18,0,13),make('plate_break.wav',0.30,1,14),make('pan_land.wav',0.16,2,15),make('round_end.wav',0.24,3,16)]
(OUT.parent/'audio-source.json').write_text(json.dumps({'source':'Original deterministic procedural sound effects created for Kitchen Clash 0.1.3. No external samples, music, melody or recordings.','generator':'tools/generate_kitchenclash_audio.py','license':'CC0-1.0','files':files},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(files))
