"""Package only receipts and complete logs belonging to the accepted engine."""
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

def sha(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def read(p):
    return json.loads(p.read_bytes())

def write(p,obj):
    p.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+"\n","utf8")

def assemble(o):
    d=o.out;d.mkdir(exist_ok=True,parents=True)
    proof=d/"evidence";proof.mkdir(exist_ok=True)
    build=o.work/o.trial
    engine=next(build.glob("unity-loader*.jar"))
    fingerprint=sha(engine)
    labs=o.work/"evidence"/o.trial
    status=read(labs/"checks.json")
    assert all(code==0 for name,code in status.items() if name not in {"strict","api-forge"}),status
    # A separate receipt records actual strict-mode rejection and survives an unmet full-plugin expectation.
    strict_result=read(o.work/"runs"/("strict-observed"+o.trial)/"result.json")
    assert strict_result["engine"]==fingerprint and strict_result["serverReady"]
    def copy(file,target):
        dest=proof/target;dest.parent.mkdir(exist_ok=True,parents=True);shutil.copy2(file,dest)
    scopes=["host","matrix","meta","data","transaction","world","boundaries","break",
            "api-forge","api-neo","defaults-forge","defaults-neo","scheduler","carry","strict","transit"]
    for key in scopes:
        test_name=key+"-observed" if key in {"strict","transit"} else key
        if key=="api-forge":test_name="api-forge-complete"
        run=o.work/"runs"/(test_name+o.trial)
        assert read(run/"result.json")["engine"]==fingerprint,(key,run)
        copy(run/"result.json",Path(key)/"result.json")
        for f in run.rglob("*"):
            if not f.is_file():continue
            if f.suffix in {".log",".png"} or f.name in {"fresh.json","restart.json","unity-mod-error.txt","unity-diagnostics.txt"}:
                copy(f,Path(key)/f.relative_to(run))
    original_strict=o.work/"runs"/("strict"+o.trial)/"strict.log"
    if original_strict.exists():copy(original_strict,"strict/initial-full-plugin-expectation.log")
    for key in ("forge","neo"):
        result=read(labs/key/"result.json")
        assert result["engine"]==fingerprint
        for f in (labs/key).rglob("*"):
            if f.suffix in (".xml",".log") or f.name=="result.json":copy(f,Path("junit")/key/f.relative_to(labs/key))
    corpus=read(labs/"corpus/result.json")
    assert corpus["after"]==fingerprint and all(group["files"]==50 for group in corpus["groups"].values())
    for key in ("sdk","ranking","corpus"):
        for f in (labs/key).iterdir():
            if f.is_file():copy(f,Path(key)/f.name)
    assert read(labs/"purity.json")["sha256"]==fingerprint
    for f in ("purity.json","checks.json"):copy(labs/f,f)
    copy(ROOT/"src/plugin/resources/mc/unity/plugins/game-events.tsv","game-events.tsv")
    copy(HERE/"AUDIT.md","AUDIT.md")
    for f in (o.work/"logs").glob(o.trial+"*.log"):copy(f,Path("drivers")/f.name)
    source=d/"Unity-0.6.2-Review-Source.zip"
    receipt=proof/"clean-source.json"
    if source.is_file() and receipt.is_file():
        cold=read(receipt)
        assert cold["byteIdentical"] and cold["loaderSHA256"]==fingerprint and cold["sourceSHA256"]==sha(source)
        import tempfile
        with tempfile.TemporaryDirectory(dir=o.work/"tmp") as scratch:
            check=Path(scratch)/"source.zip"
            clean_rebuild.build(check)
            if sha(check)!=sha(source):
                clean_rebuild.check(source,engine,o.cache/"mojang-server-26.2.jar",o.work/"tmp",receipt)
    else:
        clean_rebuild.check(source,engine,o.cache/"mojang-server-26.2.jar",o.work/"tmp",receipt)
    shutil.copy2(engine,d/engine.name)
    assert sha(d/engine.name)==fingerprint
    inventory={p.relative_to(proof).as_posix():{"bytes":p.stat().st_size,"sha256":sha(p)} for p in sorted(proof.rglob("*"))
               if p.is_file() and p!=proof/"verification.json"}
    write(proof/"verification.json",{"engine":fingerprint,"source":sha(source),"minecraft":"26.2","allOfficialBehaviorVerified":False,
        "tagCreated":False,"strictLuckPermsEnabled":strict_result["luckPermsEnabled"],"logScope":"Complete driver-captured process streams and game log files from the listed QA runs. No excerpt slicing.",
        "runs":scopes,"files":inventory})
    archive=d/"Unity-0.6.2-Review-Evidence.zip"
    with zipfile.ZipFile(archive,"w",compression=zipfile.ZIP_DEFLATED,compresslevel=6) as z:
        for f in sorted(proof.rglob("*")):
            if f.is_file():z.write(f,f.relative_to(proof).as_posix())
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None
        for name,info in inventory.items():
            with z.open(name) as f:assert hashlib.file_digest(f,"sha256").hexdigest()==info["sha256"]
    (d/"SHA256SUMS").write_text("".join(sha(p)+"  "+p.name+"\n" for p in [d/engine.name,source,archive]),"ascii")
    print((d/"SHA256SUMS").read_text(),flush=True)

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("work","cache","out"):p.add_argument("--"+k,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--trial",required=True)
    assemble(p.parse_args())
