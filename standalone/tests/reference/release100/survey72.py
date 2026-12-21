"""Compare the same scanner and the same literal corpus twice. Count static references, not runtime passes."""
import collections,hashlib,json,os,subprocess,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def sha(file):
    with file.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def compare(previous,engine,corpus,cache,out):
    out.mkdir(exist_ok=True,parents=True)
    checker=HERE.parents[1]/"CorpusPreflight.java"
    results={"before":sha(previous),"after":sha(engine),"scanner":sha(checker),"platforms":{}}
    for platform in ("forge","neoforge","fabric"):
        directory=corpus/platform
        manifest={p.name:sha(p) for p in sorted(directory.glob("*.jar"))}
        assert len(manifest)==50
        phases={}
        for side,jar in (("before",previous),("after",engine)):
            cp=os.pathsep.join(map(str,[out,jar,cache/"versions/26.2/server-26.2.jar",*sorted((cache/"libraries").rglob("*.jar"))]))
            if platform=="forge":
                subprocess.run(["javac","--release","25","-proc:none","-cp",cp,"-d",out,checker],cwd=out,check=True)
            target=out/(side+"-"+platform+".json")
            subprocess.run(["java","-XX:ActiveProcessorCount=4","-Xmx1400m","-cp",cp,"CorpusPreflight",directory,target],cwd=out,check=True)
            phases[side]=json.loads(target.read_bytes())
            assert set(phases[side])==set(manifest)
        assert {p.name:sha(p) for p in directory.glob("*.jar")}==manifest
        a,b=phases.values()
        assert all(a[n]["classes"]==b[n]["classes"] for n in manifest)
        def stats(rows):
            frequency=collections.Counter(s for v in rows.values() for s in set(v["missing"]))
            return dict(clear=sum(not v["missing"] for v in rows.values()),missing=sum(frequency.values()),
                    descriptors=sum(bool(v["descriptor"]) for v in rows.values()),
                    top20=sorted(frequency.items(),key=lambda e:(-e[1],e[0]))[:20])
        changes={k:sorted(set(b[k]["missing"])-set(a[k]["missing"])) for k in manifest}
        results["platforms"][platform]=dict(before=stats(a),after=stats(b),sha256=manifest,
            newlyClear=[k for k in manifest if a[k]["missing"] and not b[k]["missing"]],
            newlyMissing={k:v for k,v in changes.items() if v})
    (out/"comparison.json").write_text(json.dumps(results,indent=2,ensure_ascii=False)+"\n","utf8")
    return results
if __name__=="__main__":compare(*(Path(f).resolve() for f in sys.argv[1:]))