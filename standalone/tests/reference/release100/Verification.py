"""Run the release audit tests in separate JVMs using only designated local inputs."""
import argparse, hashlib, json, os, re, subprocess, sys
from pathlib import Path

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
def sha(path):
    with path.open("rb") as inp:return hashlib.file_digest(inp,"sha256").hexdigest()

def run(o):
    out=o.out
    out.mkdir(parents=True,exist_ok=True)
    scratch=out/"tmp"
    scratch.mkdir(exist_ok=True)
    os.environ.update(TEMP=str(scratch),TMP=str(scratch),JAVA_TOOL_OPTIONS="-Djava.io.tmpdir="+str(scratch)+" -XX:-UsePerfData -XX:ActiveProcessorCount=4")
    engine=o.engine
    van=o.cache/"versions/26.2/server-26.2.jar"
    def invoke(name,args):
        path=out/(name+".log")
        with path.open("wb") as log:
            rc=subprocess.run(args,stdout=log,stderr=subprocess.STDOUT,cwd=scratch).returncode
        data=path.read_bytes().decode("utf8","replace")
        print(name,rc,data[-350:],flush=True)
        if rc:raise RuntimeError(name+" failed. See "+str(path))
        return data
    def suite(name,script,values):
        args=[sys.executable,"-B",script,"--out",out/name]
        for k,v in values.items():args+=["--"+k,v]
        invoke(name,args)
    for group in o.groups:
        if group=="purity":
            invoke(group,[sys.executable,"-B",HERE.parent/"purity/artifact.py",engine,out/"purity.json"])
        elif group=="contracts":
            names=dict(prefix="PrefixContract",exact="ExactContract",anchors="RouteAnchors",transfer="TransferContract",attachment="TransferAttachments",lazy="TransferLazyAnchors",blocks="BlockStageCheck",platformData="PlatformData")
            cp=os.pathsep.join(map(str,[scratch,engine,van,*sorted((o.cache/"libraries").rglob("*.jar"))]))
            invoke("contract-compile",["javac","-proc:none","-encoding","UTF-8","--release","25","-cp",cp,"-d",scratch,*[HERE/(c+".java") for c in names.values()]])
            for key,cls in names.items():
                source=HERE/(cls+".java")
                main=re.search(r"(?m)^package ([\w.]+);",source.read_text("utf8"))[1]+"."+cls
                data=invoke(key,["java","-ea","-cp",cp,main,van])
                lines=[l.strip() for l in data.splitlines() if "PASS " in l or "cleanup=1" in l]
                assert lines,cls
                (out/(key+".json")).write_text(json.dumps(dict(engine=sha(engine),source=sha(source),output=lines[-1].split("[STDOUT]: ")[-1],anchors=lines),indent=2),"utf8")
        elif group=="sdk":
            suite(group,HERE.parent/"review61/sdk_coverage.py",dict(engine=engine,sdk=o.sdk,spi=o.reference/"forgespi-8.0.0.jar"))
        elif group in ("forge","neo"):
            options=dict(engine=engine,sdk=o.sdk,cache=o.cache,annotations=ROOT/"standalone/vendor/bukkit/annotations-26.1.0.jar",junit=o.reference/"junit-platform-console-standalone-1.11.4.jar")
            if group=="forge":
                options.update(spi=o.reference/"forgespi-8.0.0.jar",source=o.reference/"forge-65.1.5-tree.zip")
            else:options.update(source=o.neo,assertj=o.reference/"assertj-core-3.27.7.jar")
            suite(group,HERE.parent/"review61"/("forge_junit.py" if group=="forge" else "upstream_junit.py"),options)
        else:
            name,fields={"processors":("ProcessorCheck","engine cache sdk"),"machines":("TransferMachines","engine cache eula mods metadata"),"bukkit":("BukkitCheck","engine cache eula paper drawers worldedit"),
                         "fabric":("FabricApiCheck","engine cache"),"bootstrap":("BootstrapVerify","engine cache"),"signals":("FabricSignalServer","engine cache eula"),
                         "client":("ClientApiCheck","engine cache"),"launcher":("LauncherCheck",""),"reload":("ReloadVerify","engine cache sdk")}[group]
            suite(group,HERE/(name+".py"),{k:getattr(o,k) for k in fields.split()})
        receipt=dict(engine=sha(engine),case=group,script=sha(Path(__file__)),exit=0)
        (out/(group+"-passed.json")).write_text(json.dumps(receipt,indent=2),"utf8")

if __name__=="__main__":
    sys.stdout.reconfigure(errors="replace")
    p=argparse.ArgumentParser()
    for key in "out engine cache eula sdk mods metadata paper drawers worldedit reference neo".split():
        p.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("groups",nargs="+")
    run(p.parse_args())
