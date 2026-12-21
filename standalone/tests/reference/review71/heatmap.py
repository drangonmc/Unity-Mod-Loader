"""Overlay direct usage and observed unhooked plugin registrations on the full SDK denominator."""
from pathlib import Path
import re, subprocess, json, collections, tempfile, hashlib

def build(test,sdk,dest,tmp):
    dest.mkdir(parents=True,exist_ok=True)
    original={}
    for side,entries in json.loads((test/"matrix.json").read_bytes()).items():
        for name,sha in entries.items():
            path=test/"instance"/side/"mods"/name
            if name in original and original[name][1]!=sha:raise ValueError(name)
            original[name]=path,sha
    for path in (test/"instance/server/plugins").glob("*.jar"):
        if path.name=="multi-probe.jar":continue
        if path.name in original:raise ValueError(path.name)
        original[path.name]=path,hashlib.sha512(path.read_bytes()).hexdigest()
    with tempfile.TemporaryDirectory(dir=tmp) as scratch:
        files=Path(scratch)/"archives.txt"
        files.write_text("".join(str(path)+"\n" for path,sha in sorted(original.values())),"utf8")
        subprocess.run(["java",Path(__file__).with_name("Usage71.java"),files,dest/"usage.tsv"],check=True,cwd=scratch)
    usage={}
    for row in (dest/"usage.tsv").read_text("utf8").splitlines()[1:]:
        p,owner,decl,n,who=row.split("\t")
        usage[(p,owner,decl)]=int(n),who
    def category(owner):
        if any(k in owner for k in ("/gametest/","/data/","/internal/","/loading/","/jsonrpc/")):return "tooling-or-internal"
        if "/client/" in owner:return "client"
        return "common"
    groups=collections.defaultdict(collections.Counter)
    ranks=[]
    for row in (sdk/"sdk-symbols.tsv").read_text("utf8").splitlines()[1:]:
        p,owner,decl,matched=row.split("\t")
        n,who=usage.get((p,owner,decl),(0,""))
        cat=category(owner)
        g=groups[p+"/"+cat]
        g["total"]+=1
        g["staticMatch"]+=int(matched=="true")
        if n:
            g["directlyReferenced"]+=1
            if matched!="true":
                g["directlyReferencedAndMissing"]+=1
                ranks.append((-n,p,cat,owner,decl,who))
    (dest/"priority.tsv").write_text("archives\tplatform\tscope\towner\tdeclaration\tcallers\n"+"".join(
        str(-n)+"\t"+"\t".join(data)+"\n" for n,*data in sorted(ranks)),"utf8")
    logs={}
    for phase in ("fresh","restart"):
        text=(test/(phase+".log")).read_text("utf8")
        text="\n".join(line for line in text.splitlines() if "Plugins registered listeners without" not in line)
        events=collections.Counter(re.findall(r"尚未验证此事件的游戏触发路径 ([\w.$]+)",text))
        logs[phase]=dict(events=len(events),registrations=sum(events.values()),byEvent=events)
    result={"distinctInputs":len(original),"scope":"Top-level author JARs only. Constant-pool owners only. No inference from missing descriptors, reflective, inherited or nested calls. Package buckets are a prioritization heuristic. No behavior verdict.",
            "groups":groups,"unverifiedEventRegistrations":logs}
    (dest/"report.json").write_text(json.dumps(result,indent=2)+"\n","utf8")
    return result
