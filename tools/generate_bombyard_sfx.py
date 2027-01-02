"""Original non-musical Foley: noise pops, impacts, rustles. No melodies or music."""
from pathlib import Path
import json, math, random, struct, wave, hashlib
ROOT=Path(__file__).resolve().parents[1]
DEST=ROOT/'src/apps/bombyard/src/main/assets/audio'
def main():
    DEST.mkdir(parents=True,exist_ok=True)
    specs={'place':(.11,12,.29),'boom':(.38,28,.55),'pickup':(.15,48,.26),'hurt':(.22,31,.32),'clear':(.34,57,.24),'rescue':(.25,65,.23)}
    records=[]
    for name,(duration,seed,gain) in specs.items():
        rng=random.Random(seed);data=bytearray();smooth=0.;prev=0.
        for i in range(int(24000*duration)):
            time=i/24000.;u=time/duration;n=rng.uniform(-1,1);smooth=.87*smooth+.13*n
            if name=='boom': value=(smooth*3+.12*n)*math.exp(-6*u)
            elif name=='place':value=(n-smooth)*math.exp(-28*u)+.4*smooth*math.exp(-7*u)
            elif name=='pickup':value=(n-prev)*(.4+.6*math.sin(math.pi*u))*math.exp(-12*u)
            elif name=='hurt':value=(.6*n+.7*smooth)*math.exp(-8*u)
            else:value=(n-smooth)*math.sin(math.pi*u)**2*math.exp(-3*u)
            prev=n;value*=min(1,i/35)*gain;data.extend(struct.pack('<h',int(max(-.95,min(.95,value))*32767)))
        path=DEST/(name+'.wav')
        with wave.open(str(path),'wb') as out:out.setnchannels(1);out.setsampwidth(2);out.setframerate(24000);out.writeframes(data)
        records.append({'file':path.name,'seconds':duration,'decodedPcmBytes':len(data),'sha256':hashlib.sha256(path.read_bytes()).hexdigest(),'source':'原创确定性噪声拟音；非音乐'})
    (DEST.parent/'audio-sources-v1.json').write_text(json.dumps(records,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(records,ensure_ascii=False,indent=2))
if __name__=='__main__':main()
