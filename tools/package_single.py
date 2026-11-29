"""Create the public single-JAR server/client distribution after runtime and upgrade verification."""
import argparse,hashlib,json,os,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
VERSION="0.4.3-Beta"
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def build(engine,evidence,out):
    verified=json.loads((evidence/"result.json").read_bytes())
    runs=verified["runs"]
    if verified["engine"]!=digest(engine) or len(runs)!=2:
        raise ValueError("This build needs fresh and restart receipts from this exact loader")
    if runs[0]["bags"]!=runs[1]["restoredBags"] or runs[0]["chest"]!=runs[1]["restoredChest"]:
        raise ValueError("Authoritative inventories and chest failed to survive the restart")
    for run in runs:
        for player in ("VolumeA","VolumeB"):
            seen=run[player]
            key=seen["chord"]
            if not (key["plainSecondary"] and key["chordMain"] and not key["plainMain"] and not key["chordSecondary"] and "+" in key["text"]):
                raise ValueError(f"Incomplete key persistence and input evidence for {player}")
            if "spectator" not in seen["spectator"] or "neo-hearts" not in seen["survival"] or seen["effects"][1]["effectDraws"]!=0:
                raise ValueError(f"Incomplete 0.4.3 HUD or effects evidence for {player}")
            all_keys,filtered=seen["bindings"]
            if not (seen["hud"].get("minecraft:diamond",0)>0 and seen["changedHud"].get("minecraft:lapis_lazuli",0)>0):
                raise ValueError(f"Missing original HUD render evidence for {player}")
            if ("minecraft:diamond" in seen["changedHud"] or abs(seen["wheel"][1]-seen["wheel"][0])!=1
                or seen["zoomify"]["title"]!="Zoomify" or not 0<filtered["entries"]<all_keys["entries"]):
                raise ValueError(f"Incomplete author command, search or wheel verification for {player}")
    with zipfile.ZipFile(engine) as z:
        assert "mc/unity/runtime/WorldMarker.class" in z.namelist()
        assert not any(p.startswith("mc/unity/qa/") for p in z.namelist())
    files={"plugins/":b"","README.md":(ROOT/"README.md").read_bytes(),"LICENSE":(ROOT/"LICENSE").read_bytes(),"NOTICE.md":(ROOT/"NOTICE.md").read_bytes()}
    for n in ("Start-Unity.cmd","Install-Unity-Client.cmd","Unity-Diagnostics.cmd"):files[n]=(ROOT/n).read_bytes()
    files[engine.name]=engine.read_bytes()
    out.parent.mkdir(parents=True,exist_ok=True);temp=out.with_suffix(".zip.tmp")
    with zipfile.ZipFile(temp,"w") as z:
        for name,data in sorted(files.items()):
            entry=zipfile.ZipInfo(name);entry.compress_type=zipfile.ZIP_DEFLATED
            z.writestr(entry,data)
    with zipfile.ZipFile(temp) as z:
        assert z.testzip() is None and [n for n in z.namelist() if n.endswith(".jar")]==[engine.name]
        for n,data in files.items():assert z.read(n)==data
    os.replace(temp,out)
    return digest(out)
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("engine","evidence","out"):p.add_argument("--"+name,type=Path,required=True)
    opts=p.parse_args();print(build(opts.engine,opts.evidence,opts.out))
