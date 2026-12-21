"""Independent Fabric Loader 0.19.5 and Fabric API 0.161.0+26.2 behavioral comparison."""
from pathlib import Path
import argparse, hashlib, io, json, os, subprocess, zipfile

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
MODULES={"fabric-api-base","fabric-resource-loader-v1","fabric-networking-api-v1","fabric-data-attachment-api-v1","fabric-events-interaction-v0"}
def digest(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def cp(paths): return os.pathsep.join(map(str,paths))
def check(o):
    out=o.out;out.mkdir(parents=True,exist_ok=True)
    classes=out/"classes";classes.mkdir(exist_ok=True)
    os.environ["TEMP"]=os.environ["TMP"]=str(out)
    os.environ["JAVA_TOOL_OPTIONS"]="-XX:-UsePerfData -Djava.io.tmpdir="+str(out)
    loader=o.loader
    assert digest(loader)=="93044e4dd46de5d8136701292f05e868da096d2c9fddb4793e4fdbcc63efc695"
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
                f=out/Path(n).name;f.write_bytes(data);modules[name]=f
    assert set(modules)==MODULES
    mc=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    official=[loader,*modules.values(),*sorted((ROOT/"standalone/lib").glob("asm-*.jar"))]
    unity=[*([o.overlay] if o.overlay else []),o.engine]
    def compile_files(files,libs):
        subprocess.run(["javac","--release","25","-encoding","UTF-8","-proc:none","-cp",cp([*libs,*mc]),"-d",classes,*files],cwd=out,check=True)
    def run(name,main,libs,args):
        r=subprocess.run(["java","-cp",cp([classes,*libs,*mc]),main,*args],cwd=out,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
        (out/(name+".log")).write_bytes(r.stdout)
        if r.returncode:raise RuntimeError(name+" failed: "+r.stdout.decode("utf8","replace")[-900:])
        return next(x.split("FABRIC_PARITY ",1)[1].strip().split(",") for x in r.stdout.decode("utf8","replace").splitlines() if "FABRIC_PARITY " in x)
    compile_files([HERE/"FabricApiParity.java",HERE/"FabricApiLaunch.java"],official)
    results={name:run(name,"qa.fabric69.FabricApiParity",libs,[name]) for name,libs in (("official",official),("unity",unity))}
    assert results["official"]==results["unity"] and results["unity"]
    launch={name:run(name+"-launch","qa.fabric69.FabricApiLaunch",libs,[name,mc[0]]) for name,libs in (("official",official),("unity",unity))}
    assert len(launch["official"])==6 and set(launch["official"])<=set(launch["unity"])
    summary={"launch":launch,"engine":digest(o.engine),"overlay":o.overlay is not None,"loader":digest(loader),"bundle":digest(bundle),"cases":results}
    (out/"result.json").write_text(json.dumps(summary,indent=2)+"\n","utf8")
    print("Fabric 0.19.5 / 0.161.0+26.2",len(results["unity"])+len(launch["official"]),"matched checks",len(launch["unity"])-len(launch["official"]),"Unity session checks")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for n in ("loader","engine","cache","out","overlay"):p.add_argument("--"+n,type=lambda s:Path(s).resolve(),required=n!="overlay")
    check(p.parse_args())
