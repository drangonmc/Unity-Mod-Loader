"""Record what actually loads in newly clear archive samples, including unsuccessful starts."""
from pathlib import Path
import argparse, json, re, zipfile
from originals72 import attempt, digest

def run(engine,cache,eula,corpus,work,survey):
    work.mkdir(parents=True,exist_ok=True)
    data={"engine":digest(engine),"results":[]}
    stats=json.loads((survey/"comparison.json").read_bytes())
    for platform,changes in stats["platforms"].items():
        for name in changes["newlyClear"]:
            file=corpus/platform/name
            assert digest(file)==changes["sha256"][name]
            row=attempt(engine,cache,eula,file,work)
            raw=(work/(file.stem+".log")).read_text("utf8",errors="replace")
            detected=re.search(r"platform mods \[([^\]]*)\]",raw)
            names=[] if not detected else [x.strip() for x in detected[1].split(",") if x.strip()]
            row.update(platform=platform,detected=names)
            if row["ready"] and row["flushed"] and row["stopped"] and row["exit"]==0:
                row["result"]="server-ready" if names else "not-loaded-on-server"
            elif "Ambiguous platform descriptors" in raw:
                row["result"]="descriptor-conflict"
            elif "Missing access member" in raw:
                row["result"]="invalid-access-target"
            elif "Invalid version range" in raw:
                row["result"]="invalid-version-range"
            else:
                row["result"]="failed"
            row["diagnostic"]=[s.replace(str(work),"<fixture>").replace(str(work).replace("\\","/"),"<fixture>") for s in row["diagnostic"]]
            data["results"].append(row)
            (work/"result.json").write_text(json.dumps(data,indent=2,ensure_ascii=False)+"\n","utf8")
    print("isolated",[(r["file"],r["result"]) for r in data["results"]],flush=True)
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("engine","cache","eula","corpus","work","survey"):
        parser.add_argument("--"+key,type=lambda p:Path(p).resolve(),required=True)
    run(**vars(parser.parse_args()))
