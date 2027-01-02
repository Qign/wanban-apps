"""Read-only candidate integrity, original assets, audio budget and actual host SDK linkage."""
import argparse, hashlib, importlib.util, io, json, struct, wave, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
def sha(data):return hashlib.sha256(data).hexdigest()
def main():
    p=argparse.ArgumentParser();p.add_argument("--repo",type=Path,required=True);p.add_argument("--host-apk",type=Path,required=True);p.add_argument("--report",type=Path,required=True);a=p.parse_args()
    source=json.loads((ROOT/"src/apps/bombyard/manifest.json").read_text(encoding="utf-8"))["items"][0]
    candidate=json.loads((a.repo/"src/apps/bombyard/manifest.json").read_text(encoding="utf-8"))["items"][0];assert source==candidate
    row=next(x for x in json.loads((a.repo/"sources/apps/index.json").read_text(encoding="utf-8"))["items"] if x["id"]==source["id"])
    assert source["id"]=="tv.wanban.bombyard" and source["version"]=="0.1.0" and source["category"]=="action"
    assert {k:v for k,v in row.items() if k not in ("file","size","sha256")}==source
    bundle=a.repo/"apps"/row["file"];raw=bundle.read_bytes();assert len(raw)==row["size"] and sha(raw)==row["sha256"]
    spec=importlib.util.spec_from_file_location("dex_scan",ROOT/"tools/tests/check_memorywarehouse_package.py");scan=importlib.util.module_from_spec(spec);spec.loader.exec_module(scan)
    assets=ROOT/"src/apps/bombyard/src/main/assets";files={"assets/"+f.relative_to(assets).as_posix():f for f in assets.rglob("*") if f.is_file()}
    audio=[];sprites=[]
    with zipfile.ZipFile(bundle) as z:
        assert z.testzip() is None and len(z.namelist())==len(set(z.namelist()))
        assert set(z.namelist())=={"manifest.json","app.dex"}|set(files)
        assert json.loads(z.read("manifest.json"))["items"][0]==source
        unpacked=sum(f.file_size for f in z.infolist());assert unpacked<=16*1024*1024 and len(z.namelist())<=512 and len(raw)<=8*1024*1024
        for name,f in files.items():assert z.read(name)==f.read_bytes(),name
        classes,types,methods,fields,_,_=scan.dex(z.read("app.dex"))
        assert all(n.startswith("Ltv/wanban/apps/bombyard/") for n in classes),sorted(classes)
        assert not any("Desktop" in n or "Checks" in n or "Playthrough" in n for n in classes)
        assert "L"+source["entry"].replace(".","/")+";" in classes
        provenance=json.loads(z.read("assets/audio-sources-v1.json"))
        for item in provenance:
            sound=z.read("assets/audio/"+item["file"]);assert sha(sound)==item["sha256"]
            with wave.open(io.BytesIO(sound)) as w:
                assert w.getnchannels()==1 and w.getsampwidth()==2 and w.getframerate()==24000
                duration=w.getnframes()/w.getframerate();pcm=w.readframes(w.getnframes())
                assert len(pcm)==item["decodedPcmBytes"] and abs(duration-item["seconds"])<0.0001 and any(pcm)
                assert 0<duration<1
            audio.append({"file":item["file"],"seconds":duration,"pcm_bytes":len(pcm),"sha256":sha(sound)})
        assert len(audio)==6 and sum(x["pcm_bytes"] for x in audio)==69600
        originals=Path("D:/AI/Codex/wanban/design/炸弹小院/炸弹小院-游戏素材-v1")
        for name in files:
            if not name.endswith(".png"):continue
            data=z.read(name);assert data[:8]==b"\x89PNG\r\n\x1a\n" and struct.unpack(">II",data[16:24])==(112,112)
            original=originals/("bombyard-"+Path(name).stem+"-v1.png");assert data==original.read_bytes()
            sprites.append({"file":name,"sha256":sha(data)})
        assert len(sprites)==16
    host_c,host_m,host_f=set(),set(),set()
    with zipfile.ZipFile(a.host_apk) as z:
        for name in z.namelist():
            if name.startswith("classes") and name.endswith(".dex"):
                cs,_,_,_,ms,fs=scan.dex(z.read(name));host_c.update(cs);host_m.update(ms);host_f.update(fs)
    for refs,defined in ((types,host_c),(methods,host_m),(fields,host_f)):
        missing={r for r in refs if r.startswith("Ltv/wanban/sdk/")}-defined;assert not missing,sorted(missing)
    for f in (ROOT/"src/apps/bombyard/src/main/java").rglob("*.java"):
        assert f.read_bytes()==(a.repo/f.relative_to(ROOT)).read_bytes(),f
    report={"id":source["id"],"version":source["version"],"bytes":len(raw),"sha256":sha(raw),"unpacked_bytes":unpacked,
        "metadata_match":True,"production_source_match":True,"dex_classes":sorted(classes),"sdk_bundled":False,"test_or_desktop_bundled":False,
        "actual_host_sdk_linkage":str(a.host_apk),"host_sha256":sha(a.host_apk.read_bytes()),"sprites":sprites,"audio":audio,"audio_pcm_total":69600,
        "published":False,"television_tested":False,"phone_tested":False}
    a.report.parent.mkdir(parents=True,exist_ok=True);a.report.write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("PASS candidate metadata, 16 original sprites, six audio samples, production source and actual host SDK linkage; "+str(len(raw))+" bytes; "+sha(raw))
if __name__=="__main__":main()
