#!/usr/bin/env python3
"""Build the approved 48-line female voice pack, with source audio and hashes.

Requires edge-tts==7.4.3 and ffmpeg. Network is used only during authoring.
Default output is the source WAV archive. Run convert_doudizhu_ogg.py for shipping OGG.
The application never invokes a TTS service.
"""
import argparse
import asyncio
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import wave

ROOT = Path(__file__).resolve().parents[1]
FORMAL = Path('D:/AI/Codex/wanban/design/斗地主')
ARCHIVE = FORMAL / '斗地主-语音素材-v0.1.2-v1'
ASSETS = ROOT / 'src/apps/doudizhu/src/main/assets/audio'
JAVA = ROOT / 'src/apps/doudizhu/src/main/java/tv/wanban/apps/doudizhu/VoiceClips.java'
VOICE = 'zh-CN-XiaoxiaoNeural'
NORMAL = 'highpass=f=100,equalizer=f=3200:t=q:w=0.8:g=2.0,loudnorm=I=-18:TP=-2:LRA=7'
STRONG = 'highpass=f=90,equalizer=f=2700:t=q:w=0.8:g=2.6,acompressor=threshold=0.1:ratio=2.4:attack=4:release=70:makeup=1.2,loudnorm=I=-16:TP=-1.5:LRA=5'
RANKS = ['3','4','5','6','7','8','9','10','j','q','k','a','2','small_joker','big_joker']
SPOKEN = ['三','四','五','六','七','八','九','十','J','Q','K','A','二','小王','大王']
LINES = [('bid_pass','不叫'),('bid_1','一分'),('bid_2','两分'),('bid_3','三分')]
LINES += [('single_'+r, text) for r,text in zip(RANKS,SPOKEN)]
LINES += [('pair_'+r, '对'+text) for r,text in zip(RANKS[:13],SPOKEN[:13])]
LINES += [('triple','三张'),('triple_single','三带一'),('triple_pair','三带二'),
          ('straight','顺子'),('pair_run','连对'),('plane','飞机'),('four_two','四带二'),
          ('bomb','炸弹'),('rocket','王炸'),('pass','不要'),('cannot_beat','要不起'),
          ('last_one','只剩一张牌了'),('last_two','只剩两张牌了'),
          ('win','我们赢了'),('lose','我们输了'),('spring','春天')]
assert len(LINES) == 48

def preserve(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists() and path.read_bytes() != data:
        raise FileExistsError('Different content already exists: '+str(path))
    if not path.exists():
        path.write_bytes(data)

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

async def main(args):
    if args.edge_tts_path:
        sys.path.insert(0, str(args.edge_tts_path))
    import edge_tts
    ffmpeg = args.ffmpeg or shutil.which('ffmpeg')
    if not ffmpeg:
        raise RuntimeError('ffmpeg is required')
    (ARCHIVE / '合成原音').mkdir(parents=True, exist_ok=True)
    (ARCHIVE / 'audio').mkdir(exist_ok=True)
    ASSETS.mkdir(parents=True, exist_ok=True)
    sem = asyncio.Semaphore(2)
    records = [None]*len(LINES)

    async def render(index, name, text):
        async with sem:
            strong = name in ('bomb','rocket','spring')
            rate, pitch, filters = ('+15%', '+8Hz', STRONG) if strong else ('+10%', '+10Hz', NORMAL)
            raw = ARCHIVE / '合成原音' / (name+'.mp3')
            wav = ARCHIVE / 'audio' / (name+'.wav')
            approved = {'pair_3': '对三', 'bomb': '炸弹'}.get(name)
            if approved:
                prefix = FORMAL/'语音试听-v2'/('斗地主-女声-'+approved+'-v2')
                preserve(raw, Path(str(prefix)+'-合成原音.mp3').read_bytes())
                preserve(wav, Path(str(prefix)+'.wav').read_bytes())
            else:
                if not raw.exists() or raw.stat().st_size == 0:
                    for attempt in range(3):
                        try:
                            await edge_tts.Communicate(text+'！', VOICE, rate=rate, pitch=pitch,
                                connect_timeout=15, receive_timeout=30).save(str(raw))
                            break
                        except Exception:
                            if attempt == 2:
                                raise
                            await asyncio.sleep(1+attempt)
                if not wav.exists():
                    subprocess.run([str(ffmpeg),'-nostdin','-hide_banner','-loglevel','error','-n',
                        '-i',str(raw),'-af',filters,'-ar','24000','-ac','1','-c:a','pcm_s16le',str(wav)], check=True)
            with wave.open(str(wav),'rb') as f:
                assert (f.getnchannels(),f.getsampwidth(),f.getframerate()) == (1,2,24000)
                ms = (f.getnframes()*1000+f.getframerate()-1)//f.getframerate()
            assert 0 < wav.stat().st_size <= 256*1024
            if args.export_wav_runtime:
                preserve(ASSETS / wav.name, wav.read_bytes())
            records[index] = dict(index=index,file=wav.name,text=text,utterance=text+'！',
                voice=VOICE,rate=rate,pitch=pitch,filter=filters,duration_ms=ms,
                bytes=wav.stat().st_size,sha256=digest(wav),source_sha256=digest(raw),
                reused_approved_v2=bool(approved))
            print(f'{index+1:02d}/48 {wav.name} {ms}ms',flush=True)

    await asyncio.gather(*(render(i,*line) for i,line in enumerate(LINES)))
    metadata = dict(status='local development; host capacity and device acceptance pending',
        provider='Microsoft Edge online TTS via edge-tts 7.4.3',voice=VOICE,
        provenance='Synthesized original game utterances; no third-party game recordings; provider output rights not inferred from tool license.',
        count=len(records),total_wav_bytes=sum(r['bytes'] for r in records),lines=records)
    data=(json.dumps(metadata,ensure_ascii=False,indent=2)+'\n').encode('utf-8')
    preserve(ARCHIVE/'斗地主-语音清单-v0.1.2-v1.json',data)
    preserve(ROOT/'src/apps/doudizhu/voice/voice-lines-v1.json',data)
    lines=['package tv.wanban.apps.doudizhu;','','/** Generated from voice-lines-v1.json; durations include encoded silence. */',
           'final class VoiceClips {','    private VoiceClips() {}',
           '    static final int BID=0, SINGLE=4, PAIR=19, TRIPLE=32, TRIPLE_SINGLE=33, TRIPLE_PAIR=34,',
           '            STRAIGHT=35, PAIR_RUN=36, PLANE=37, FOUR_TWO=38, BOMB=39, ROCKET=40,',
           '            PASS=41, CANNOT_BEAT=42, LAST_ONE=43, LAST_TWO=44, WIN=45, LOSE=46, SPRING=47;',
           '    static final String[] FILES={']
    lines += ['        '+json.dumps(r['file'])+(',' if i<47 else '') for i,r in enumerate(records)]
    lines += ['    };','    static final int[] DURATION_MS={'+','.join(str(r['duration_ms']) for r in records)+'};',
              '    static int forMove(Rules.Move move){',
              '        switch(move.type){',
              '            case Rules.SINGLE:return SINGLE+move.high;',
              '            case Rules.PAIR:return PAIR+move.high;',
              '            case Rules.TRIPLE:return TRIPLE;',
              '            case Rules.TRIPLE_SINGLE:return TRIPLE_SINGLE;',
              '            case Rules.TRIPLE_PAIR:return TRIPLE_PAIR;',
              '            case Rules.STRAIGHT:return STRAIGHT;',
              '            case Rules.PAIR_RUN:return PAIR_RUN;',
              '            case Rules.PLANE:case Rules.PLANE_SINGLE:case Rules.PLANE_PAIR:return PLANE;',
              '            case Rules.FOUR_SINGLE:case Rules.FOUR_PAIR:return FOUR_TWO;',
              '            case Rules.BOMB:return BOMB;',
              '            case Rules.ROCKET:return ROCKET;',
              '            default:return -1;',
              '        }','    }','}']
    if args.export_wav_runtime:
        preserve(JAVA,('\n'.join(lines)+'\n').encode('utf-8'))
    print('Completed source WAV archive. Run convert_doudizhu_ogg.py for shipping assets.',flush=True)

if __name__ == '__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--edge-tts-path',type=Path)
    parser.add_argument('--ffmpeg',type=Path)
    parser.add_argument('--export-wav-runtime',action='store_true',help='Historical WAV candidate only; release uses convert_doudizhu_ogg.py')
    asyncio.run(main(parser.parse_args()))
