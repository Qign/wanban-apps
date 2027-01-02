"""Convert the archived approved WAV voices to the approved Vorbis q3 preset."""
import hashlib
import json
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
FORMAL = Path('D:/AI/Codex/wanban/design/斗地主')
SOURCE = FORMAL / '斗地主-语音素材-v0.1.2-v1'
DEST = FORMAL / '斗地主-语音OGG素材-v0.1.2-v1'
ASSETS = ROOT / 'src/apps/doudizhu/src/main/assets/audio'

def digest(data):
    return hashlib.sha256(data).hexdigest()

def preserve(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists() and path.read_bytes() != data:
        raise FileExistsError('Different content already exists: ' + str(path))
    if not path.exists():
        path.write_bytes(data)

def main():
    catalog = json.loads((SOURCE / '斗地主-语音清单-v0.1.2-v1.json').read_text(encoding='utf-8'))
    records = []
    for row in catalog['lines']:
        wav = SOURCE / 'audio' / row['file']
        assert digest(wav.read_bytes()) == row['sha256']
        ogg = DEST / 'audio' / (wav.stem + '.ogg')
        ogg.parent.mkdir(parents=True, exist_ok=True)
        if not ogg.exists():
            subprocess.run(['ffmpeg', '-hide_banner', '-loglevel', 'error', '-n', '-i', str(wav),
                            '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '3',
                            '-ar', '24000', '-ac', '1', str(ogg)], check=True)
        info = json.loads(subprocess.check_output(['ffprobe', '-v', 'error', '-show_entries',
            'stream=codec_name,sample_rate,channels,duration', '-of', 'json', str(ogg)]))['streams'][0]
        assert (info['codec_name'], int(info['sample_rate']), info['channels']) == ('vorbis', 24000, 1)
        assert abs(float(info['duration']) * 1000 - row['duration_ms']) < 1
        decoded = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', str(ogg), '-f', 's16le',
                                          '-acodec', 'pcm_s16le', '-ar', '24000', '-ac', '1', '-'])
        assert 0 < len(decoded) <= 1000000
        preserve(ASSETS / ogg.name, ogg.read_bytes())
        old = ASSETS / wav.name
        if old.exists():
            assert digest(old.read_bytes()) == row['sha256']
            backup = ROOT / 'build/doudizhu-original-wav' / wav.name
            backup.parent.mkdir(parents=True, exist_ok=True)
            if backup.exists():
                raise FileExistsError('Backup already exists while WAV is still active: ' + str(backup))
            shutil.move(str(old), str(backup))
        records.append(dict(row, file=ogg.name, bytes=ogg.stat().st_size, sha256=digest(ogg.read_bytes()),
            source_wav_file=wav.name, source_wav_bytes=wav.stat().st_size, source_wav_sha256=row['sha256'],
            decoded_pcm_bytes=len(decoded)))
    result = dict(catalog, status='OGG release assets; device acceptance pending',
                  codec='Vorbis', encoder='ffmpeg libvorbis -q:a 3 -ar 24000 -ac 1 -map_metadata -1',
                  total_ogg_bytes=sum(r['bytes'] for r in records), lines=records)
    data = (json.dumps(result, ensure_ascii=False, indent=2) + '\n').encode('utf-8')
    preserve(DEST / '斗地主-OGG语音清单-v0.1.2-v1.json', data)
    preserve(ROOT / 'src/apps/doudizhu/voice/voice-lines-ogg-v1.json', data)
    java = ROOT / 'src/apps/doudizhu/src/main/java/tv/wanban/apps/doudizhu/VoiceClips.java'
    text = java.read_text(encoding='utf-8').replace('voice-lines-v1.json', 'voice-lines-ogg-v1.json').replace('.wav"', '.ogg"')
    java.write_text(text, encoding='utf-8')
    assert len(records) == 48 and len(list(ASSETS.iterdir())) == 48
    print(json.dumps({'clips': len(records), 'wav_bytes': catalog['total_wav_bytes'],
                      'ogg_bytes': result['total_ogg_bytes'], 'decoded_pcm_bytes': sum(r['decoded_pcm_bytes'] for r in records)}, indent=2))

if __name__ == '__main__':
    main()
