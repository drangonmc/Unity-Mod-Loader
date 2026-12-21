"""Compile once against the official API and compare Fabric Lookup and PlayerLookup behavior."""
from pathlib import Path
import argparse, hashlib, io, json, os, subprocess, zipfile

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
MODULES={"fabric-api-base","fabric-api-lookup-api-v1","fabric-networking-api-v1","fabric-lifecycle-events-v1"}
def digest(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def cp(paths):
    return os.pathsep.join(map(str,paths))

def check(o):
    out=o.out
    out.mkdir(parents=True,exist_ok=True)
    classes=out/"classes"
    classes.mkdir(exist_ok=True)
    os.environ["TEMP"]=os.environ["TMP"]=str(out)
    os.environ["JAVA_TOOL_OPTIONS"]="-XX:-UsePerfData -Djava.io.tmpdir="+str(out)
    assert digest(o.loader)=="93044e4dd46de5d8136701292f05e868da096d2c9fddb4793e4fdbcc63efc695"
    bundle=ROOT/"standalone/vendor/fabric-api-0.161.0+26.2.jar"
    assert digest(bundle)=="e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a"
    modules={}
    with zipfile.ZipFile(bundle) as z:
        for n in z.namelist():
            if not n.endswith(".jar"): continue
            data=z.read(n)
            with zipfile.ZipFile(io.BytesIO(data)) as jar:
                name=json.loads(jar.read("fabric.mod.json"))["id"]
            if name in MODULES:
                f=out/Path(n).name
                f.write_bytes(data)
                modules[name]=f
    assert set(modules)==MODULES
    mc=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    official=[o.loader,*modules.values(),*sorted((ROOT/"standalone/lib").glob("asm-*.jar"))]
    unity=[*([o.overlay] if o.overlay else []),o.engine]
    source=HERE/"FabricApiLookup.java"
    subprocess.run(["javac","--release","25","-encoding","UTF-8","-proc:none","-cp",cp([*official,*mc]),"-d",classes,source],cwd=out,check=True)
    def run(name,libs):
        command=["java","-cp",cp([classes,*libs,*mc]),"qa.fabric70.FabricApiLookup",name]
        result=subprocess.run(command,cwd=out,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
        (out/(name+".log")).write_bytes(result.stdout)
        log=result.stdout.decode("utf8","replace")
        if result.returncode:raise RuntimeError(name+" failed: "+log[-1500:])
        return next(x.split("FABRIC_LOOKUP ",1)[1].strip().split(",") for x in log.splitlines() if "FABRIC_LOOKUP " in x)
    common=run("official",official)
    actual=run("unity",unity)
    assert common and common==actual[:len(common)] and len(actual)>len(common)
    summary={"engine":digest(o.engine),"overlay":o.overlay is not None,"loader":digest(o.loader),"bundle":digest(bundle),
             "modules":{m:digest(file) for m,file in modules.items()},"testSource":digest(source),
             "official":common,"unity":actual[:len(common)],"local":actual[len(common):]}
    (out/"result.json").write_text(json.dumps(summary,indent=2)+"\n","utf8")
    print("Fabric",len(common),"official parity,",len(summary["local"]),"session/access checks")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for n in ("loader","engine","cache","out","overlay"):p.add_argument("--"+n,type=lambda s:Path(s).resolve(),required=n!="overlay")
    check(p.parse_args())
