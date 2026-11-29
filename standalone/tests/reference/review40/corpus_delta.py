"""Compare references in the exact same original JARs against two Unity binaries without launching those mods."""
import argparse,hashlib,json,os,subprocess
from pathlib import Path
def hashfile(path):
    with path.open("rb") as stream:return hashlib.file_digest(stream,"sha256").hexdigest()
def measure(o):
    d=o.out;d.mkdir(exist_ok=True,parents=True)
    libs=[o.cache/"client-home/versions/26.2/26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    src=Path(__file__).resolve().parents[2]/"CorpusPreflight.java"
    result={"before":hashfile(o.before),"after":hashfile(o.after),"measure":"All class files in each top-level JAR, static Unity symbol and descriptor checks","groups":{}}
    for platform in ("forge","neoforge","fabric"):
        jars=sorted((o.corpus/platform).glob("*.jar"))
        matrix={f.name:hashfile(f) for f in jars}
        snapshots=[]
        for label,engine in [("before",o.before),("after",o.after)]:
            path=d/(label+"-"+platform+".json")
            subprocess.run(["java","-Xmx1800m","-XX:ActiveProcessorCount=2","-cp",os.pathsep.join(map(str,[engine,*libs])),src,o.corpus/platform,path],check=True)
            data=json.loads(path.read_bytes());assert set(data)==set(matrix)
            snapshots.append(data)
        def count(data):
            return dict(clear=sum(not row["missing"] and not row["descriptor"] for row in data.values()),missingReferences=sum(len(row["missing"]) for row in data.values()))
        a,b=snapshots
        result["groups"][platform]=dict(files=len(jars),jars=matrix,before=count(a),after=count(b),
            improved={k:sorted(set(a[k]["missing"])-set(b[k]["missing"])) for k in a if set(a[k]["missing"])-set(b[k]["missing"])},
            worsened={k:sorted(set(b[k]["missing"])-set(a[k]["missing"])) for k in a if set(b[k]["missing"])-set(a[k]["missing"])})
        group=result["groups"][platform]
        explained={};unexplained={}
        for jar,added in group.pop("worsened").items():
            for reason in added:
                owner=reason.removeprefix("Unsupported platform member: ").split(".",1)[0]
                detail=reason.startswith("Unsupported platform member: ") and "Unsupported platform type: "+owner in a[jar]["missing"]
                (explained if detail else unexplained).setdefault(jar,[]).append(reason)
        group["newlyVisibleMembersOfPreviouslyMissingTypes"]=explained
        group["newUnexplainedGaps"]=unexplained
    (d/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("before","after","cache","corpus","out"):p.add_argument("--"+k,type=lambda s:Path(s).resolve(),required=True)
    measure(p.parse_args())
