"""Compatibility entry point. A Unity 1.0.0 runtime must always include its independently linked libraries."""
import argparse,hashlib,json,os,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
VERSION="1.0.0"
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def build(engine,evidence,out):
    if engine.name!=f"unity-loader-{VERSION}.jar":
        return legacy(engine,evidence,out)
    import distribution
    if not __debug__:raise RuntimeError("Verification requires Python assertions")
    report=json.loads((evidence/"verification.json").read_bytes())
    if report.get("candidate")!=VERSION or digest(engine)!=report["engine"]:
        raise ValueError("The candidate does not match the verification report")
    for name,expected in report["files"].items():
        path=(evidence/name).resolve()
        if not path.is_relative_to(evidence.resolve()) or digest(path)!=expected:
            raise ValueError("Invalid evidence "+name)
    session=json.loads((evidence/"session/result.json").read_bytes())
    a,b=(session["runs"][k] for k in ("fresh","restart"))
    if session["engine"]!=report["engine"] or a["bags"]!=b["bags"] or a["serverInventory"]!=b["serverInventory"]:
        raise ValueError("Runtime or persisted inventories differ")
    if json.loads((evidence/"disk.json").read_bytes())["bags"]!=b["bags"]:
        raise ValueError("Offline NBT does not match the second login")
    if not all(report.get(key) for key in ("callerOwnedMixedTransactions","wholeStackAndPartialCapacity",
                                              "unrelatedEditPreserved","networkDisconnectAndContendedWithdrawal")):
        raise ValueError("Missing transaction checks")
    folder=engine.resolve().parent
    if out.resolve().is_relative_to(folder):raise ValueError("Archive outside the runtime directory")
    inventory={p.relative_to(folder).as_posix():digest(p) for p in folder.rglob("*") if p.is_file()}
    if inventory!=report["distributionFiles"]:raise ValueError("Runtime inventory mismatch")
    out.parent.mkdir(parents=True,exist_ok=True)
    distribution.package(folder,out)
    return digest(out)

def legacy(engine,evidence,out):
    verified=json.loads((evidence/"result.json").read_bytes())
    runs=verified["runs"]
    if verified["engine"]!=digest(engine) or len(runs)!=2:
        raise ValueError("This build needs fresh and restart receipts from this exact loader")
    first,second=runs
    if "jei" in verified:
        if first["bags"]!=second["restoredBags"] or first["bags"]!=second["bags"]:
            raise ValueError("JEI restart inventory mismatch")
        for run in runs:
            for player in ("VolumeA","VolumeB"):
                row=run["players"][player]
                if not row["gpu"] or row["search"]["match"]!="minecraft:iron_block" or row["recipe"]["inputSlots"]!=9 or row["chest"]["ironBlocks"]!=1:
                    raise ValueError("Missing JEI GUI or persistence evidence")
        for row in first["players"].values():
            if row["transfer"]["gridIron"]!=9 or row["crafted"]["ironBlocks"]!=1 or "filled=true ingots=9 blocks=0" not in row["serverGrid"]:
                raise ValueError("JEI transfer quantities diverged")
        return archive(engine,out)
    if first["bags"]!=second["restoredBags"] or second["disconnected"]!=[0,0]:
        raise ValueError("Persisted inventory or disconnected network mismatch")
    if first["network"]!=[11,14,13] or second["network"][:2]!=[13,13] or second["network"][-2]-second["network"][-1]!=1:
        raise ValueError("Authoritative network counts diverged")
    for player in ("VolumeA","VolumeB"):
        craft=first["players"][player]["craft"]
        if craft["cable"]!="toms_storage:inventory_cable" or craft["count"]!=6:
            raise ValueError("Author cable recipe failed")
    for run in runs:
        for player in ("VolumeA","VolumeB"):
            observed=run["players"][player]
            if not observed["gpu"] or len(observed["commands"])<2:
                raise ValueError("Missing real client or command-tree observations")
    if "empty=false filled=true" not in first["reloadedConditions"] or "empty=false filled=true" not in second["conditions"]:
        raise ValueError("Resource reload and persisted tag conditions must agree")
    return archive(engine,out)

def archive(engine,out):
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
