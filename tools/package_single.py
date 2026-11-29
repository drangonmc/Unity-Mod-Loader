"""Create the public single-JAR server/client distribution after runtime and upgrade verification."""
import argparse,hashlib,json,os,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
VERSION="0.4.1-Beta"
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def build(engine,evidence,out):
    verified=json.loads((evidence/"result.json").read_bytes())
    runs = verified["runs"]
    if verified["engine"] != digest(engine) or len(runs) != 2 or runs[0]["bags"] != runs[1]["bags"]:
        raise ValueError("Fresh and restart receipts must use this loader and preserve both inventories")
    for run in runs:
        for index, player in enumerate(("VolumeA", "VolumeB")):
            compass, stick = (run[player][key] for key in ("paddlingCompass", "paddlingStick"))
            if not (compass["rowing"] and stick["rowing"] and compass["height"] > 0.85 and stick["height"] < 0.3):
                raise ValueError(f"Missing Boat Item View gameplay evidence for {player}")
            open_path, wall = (run["sound"][key][index] for key in ("open", "wall"))
            if not (wall[0] < open_path[0] or wall[1] < open_path[1]):
                raise ValueError(f"Missing acoustic occlusion evidence for {player}")
            if run["bags"][player].get("4") != f"minecraft:gold_ingot*{7+index}@0":
                raise ValueError(f"Unexpected saved inventory for {player}")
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
