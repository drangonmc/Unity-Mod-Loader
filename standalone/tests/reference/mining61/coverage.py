"""Rank exact remaining declarations by affected JARs, then static bytecode call sites."""
import argparse,csv,json,hashlib,subprocess
from collections import defaultdict
from pathlib import Path
HERE=Path(__file__).resolve().parent
def digest(p):
    with p.open("rb")as f:return hashlib.file_digest(f,"sha256").hexdigest()
def measure(o):
    earlier=o.before/"extensions-ranking.json"
    if earlier.is_file():
        baseline=json.loads(earlier.read_bytes())
        scope={(row["owner"],row["method"]) for row in baseline["ranking"] if not row["matchedNow"]}
        total=baseline["total"]
        assert len(scope)==baseline["remaining"]
    else:
        baseline=json.loads((o.before/"block-item-coverage.json").read_bytes())
        scope={(owner,sig[2:]) for owner,row in baseline["interfaces"].items() for sig in row["remaining"]}
        total=sum(row["sdkMembers"] for row in baseline["interfaces"].values())
    start=len(scope)
    inputs={}
    for folder in (o.corpus/"forge",o.corpus/"neoforge",o.mods,o.authors):
        for p in sorted(folder.glob("*.jar")):
            inputs.setdefault(digest(p),p)
    if earlier.is_file():
        missing=set(baseline["inputs"].values())-set(inputs)
        if missing:raise ValueError("Missing "+str(len(missing))+" baseline author hashes")
    o.out.mkdir(parents=True,exist_ok=True);output=o.out/"author-instructions.tsv"
    subprocess.run(["java","-Xmx1500m",HERE.parent/"review61/ExtensionUses.java",o.sdk/"forge.jar",o.sdk/"neo.jar",o.client,output,"--calls",*inputs.values()],check=True)
    rows={key:dict(owner=key[0],method=key[1],jars=set(),invokes=0,overrides=0) for key in scope}
    with output.open(encoding="utf8")as f:
        for row in csv.DictReader(f,delimiter="\t"):
            key=row["sdkOwner"],row["member"]
            if key not in rows:continue
            entry=rows[key];entry["jars"].add(row["jar"])
            entry["invokes" if row["kind"]=="invoke" else "overrides"]+=int(row["count"])
    with (o.after/"sdk-symbols.tsv").open(encoding="utf8")as f:
        declared={(r["owner"],r["declaration"][2:]):r["matched"]=="true" for r in csv.DictReader(f,delimiter="\t") if r["declaration"].startswith("M ")}
    results=sorted(rows.values(),key=lambda r:(-len(r["jars"]),-r["invokes"],-r["overrides"],r["owner"],r["method"]))
    for r in results:r["jars"]=sorted(r["jars"]);r["matchedNow"]=declared[r["owner"],r["method"]]
    added=sum(r["matchedNow"] for r in results)
    summary=dict(engine=digest(o.engine),baseline=baseline["engine"],inputs={p.name:h for h,p in inputs.items()},
                 scope="Direct invoke instructions and subclass declarations in unmodified JARs, not runtime execution counts. Universal archives may contain inactive-side classes. Indirect reflection and nested-only calls are not counted.",
                 beforeMatched=total-start,newlyMatched=added,total=total,remaining=start-added,ranking=results)
    (o.out/"extensions-ranking.json").write_text(json.dumps(summary,indent=2),"utf8")
    print("new",added,"remaining",start-added,"unique input bytes",len(inputs))
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("before","after","corpus","mods","authors","client","sdk","engine","out"):p.add_argument("--"+key,required=True,type=lambda s:Path(s).resolve())
    measure(p.parse_args())
