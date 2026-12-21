"""Build one local review candidate from its source and retain only hash-bound acceptance receipts."""
import argparse
import hashlib
import json
import shutil
import sys
import zipfile
from pathlib import Path

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
import clean_rebuild

def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def record(p):
    return json.loads(p.read_bytes())

def deliver(o):
    o.out.mkdir(parents=True,exist_ok=True)
    proof=o.out/"evidence"
    proof.mkdir(exist_ok=True)
    def copy(src,dst):
        dest=proof/dst;dest.parent.mkdir(exist_ok=True,parents=True);shutil.copy2(src,dest)
    sha=digest(o.engine)
    mapping=record(o.inputs)
    accepted={}
    for name,source in mapping["runs"].items():
        result=record(o.work/"runs"/source/"result.json")
        assert result["engine"]==sha,(name,result["engine"],sha)
        accepted[name]={"result":"passed","engine":sha}
        assert result.get("luckPermsEnabled",True)
        directory=o.work/"runs"/source
        for f in directory.rglob("*"):
            if f.is_file() and (f.suffix in {".log",".png"} or f.name in {"result.json","fresh.json","restart.json","observed.json"}):
                copy(f,Path(name)/f.relative_to(directory))
    # Verify paired native hosts, both clients, restored saves and explicit feature observations.
    m=record(proof/"matrix/result.json")
    assert len(m["matrix"]["server"])==107 and len(m["plugins"])==18
    assert len(m["matrix"]["VolumeA"])==len(m["matrix"]["VolumeB"])==115
    assert m["runs"]["fresh"]["players"]==m["runs"]["restart"]["players"] and m["runs"]["fresh"]["bags"]==m["runs"]["restart"]["bags"]
    assert m["runs"]["fresh"]["carryOn"]["contents"]=="7 emeralds" and len(m["runs"]["restart"]["carriedBarrel"])==2
    strict=record(proof/"strict/result.json")
    assert strict["strict"] and strict["luckPermsEnabled"] and not strict["rejectedEvents"]
    host=record(proof/"host/result.json")
    for data in host["cases"].values():assert data["doubleChest"] and data["commandEvents"]["choices"]==["u63server"] and data["commandEvents"]["tree"]
    assert set(host["cases"])=={"paper","unity"}
    assert record(proof/"platform/result.json")["calls"]=={"FABRIC":2,"NEO":2}
    assert "U63_REFUNDS cursor=5 sourceSlot=7 fullSlots=36" in (proof/"refund/transaction.log").read_text("utf8",errors="replace")
    assert "REVIEW_TRANSITIONS wax=gold oxide=iron fuel=437" in (proof/"maps/data.log").read_text("utf8",errors="replace")
    assert "SAVE63 gzip=true paper=39 neo=39 legacy=39" in record(proof/"saves/result.json")["observed"]
    caps=record(proof/"capability/result.json")["hosts"]
    assert caps["official"]["result"]==caps["unity"]["result"]=="stored=37 loaded=37 invalidated=true"
    summary=o.work/"evidence"/mapping["build"]
    for name,count in [("forge",40),("neo",175)]:
        result=record(summary/name/"result.json")
        assert result["engine"]==sha
        for side in ("official","unity"):
            tests=result["cases"][side]["tests"]
            assert len(tests)==count and set(tests.values())=={"passed"}
        for f in (summary/name).rglob("*"):
            if f.suffix in {".xml",".log"} or f.name=="result.json":copy(f,Path("junit")/name/f.relative_to(summary/name))
    assert record(summary/"sdk/sdk-coverage.json")["engine"]==sha
    assert record(summary/"ranking/extensions-ranking.json")["engine"]==sha
    corpus=record(summary/"corpus/result.json")
    assert corpus["after"]==sha and all(v["files"]==50 and not v["newUnexplainedGaps"] for v in corpus["groups"].values())
    for name in ["sdk","ranking","corpus"]:
        for f in (summary/name).iterdir():
            if f.is_file():copy(f,Path(name)/f.name)
    purity=record(summary/"purity.json")
    assert purity["sha256"]==sha and not any(purity["matches"].values()) and not purity["missingOrChangedSources"]
    copy(summary/"purity.json","purity.json")
    copy(o.inputs,"inputs.json");copy(HERE/"AUDIT.md","AUDIT.md");copy(ROOT/"MAINTENANCE.md","MAINTENANCE.md")
    for name in mapping["historicalLogs"]:
        copy(o.work/"logs"/name,Path("prior-attempts")/name)
    for name in mapping["driverLogs"]:copy(o.work/"logs"/name,Path("drivers")/name)
    (proof/"checks.json").write_text(json.dumps(accepted,indent=2),"utf8")
    src=o.out/"Unity-0.6.3-Beta-Source.zip"
    clean_rebuild.check(src,o.engine,o.cache/"mojang-server-26.2.jar",o.work/"tmp",proof/"clean-source.json")
    target=o.out/o.engine.name;shutil.copy2(o.engine,target);assert digest(target)==sha
    files={p.relative_to(proof).as_posix():{"bytes":p.stat().st_size,"sha256":digest(p)} for p in sorted(proof.rglob("*")) if p.is_file() and p.name!="verification.json"}
    (proof/"verification.json").write_text(json.dumps({"minecraft":"26.2","version":"0.6.3-Beta","engine":sha,
        "sourceSHA256":digest(src),"tagCreated":False,"allOfficialBehaviorVerified":False,"files":files},indent=2),"utf8")
    evidence=o.out/"Unity-0.6.3-Beta-Evidence.zip"
    with zipfile.ZipFile(evidence,"w",compression=zipfile.ZIP_DEFLATED)as z:
        for p in sorted(proof.rglob("*")):
            if p.is_file():z.write(p,p.relative_to(proof).as_posix())
    with zipfile.ZipFile(evidence)as z:
        assert z.testzip() is None
        for n,row in files.items():
            with z.open(n) as f:assert hashlib.file_digest(f,"sha256").hexdigest()==row["sha256"]
    (o.out/"SHA256SUMS").write_text("".join(digest(p)+"  "+p.name+"\n" for p in [target,src,evidence]),"ascii")
    print((o.out/"SHA256SUMS").read_text("ascii"))
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("work","cache","out","engine","inputs"):parser.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    deliver(parser.parse_args())
