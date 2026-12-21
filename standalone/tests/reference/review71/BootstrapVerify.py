"""Offline verification on both sides and isolated bytecode guard checks."""
import argparse, hashlib, json, os, subprocess
from pathlib import Path
HERE=Path(__file__).resolve().parent

def run(engine, cache, out):
    out.mkdir(parents=True,exist_ok=True)
    classes=out/"classes"
    classes.mkdir(exist_ok=True)
    cp=os.pathsep.join(map(str,[classes,engine,cache/"versions/26.2/server-26.2.jar",*sorted((cache/"libraries").rglob("*.jar"))]))
    env=dict(os.environ,TMP=str(out),TEMP=str(out))
    sources=[HERE/"BootstrapGate.java",HERE/"BootstrapChecks.java",HERE/"BootstrapNetwork.java"]
    subprocess.run(["javac","-proc:none","-encoding","UTF-8","--release","25","-cp",cp,"-d",classes,*sources],cwd=out,env=env,check=True)
    summary={"engine":hashlib.sha256(engine.read_bytes()).hexdigest()}
    for name,expected in (("BootstrapChecks",8),("BootstrapNetwork",2),("BootstrapGate",2)):
        namespace="mc.unity.core." if name=="BootstrapNetwork" else "mc.unity.bootstrap."
        log=out/(name+".log")
        process=subprocess.run(["java","-Xverify:all","-Djava.io.tmpdir="+str(out),"-cp",cp,namespace+name,engine,cache],
                cwd=out,env=env,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=900)
        log.write_bytes(process.stdout+b"\n"+process.stderr)
        lines=[line.split("[STDOUT]: ",1)[-1] for line in process.stdout.decode("utf8",errors="replace").splitlines()]
        if process.returncode:raise RuntimeError(name+" failed: "+process.stderr.decode("utf8",errors="replace")[-1500:])
        summary[name]=[line for line in lines if line.startswith(("BOOTSTRAP_GATE","PASS "))]
        if len(summary[name])!=expected:raise AssertionError(summary)
        print(*summary[name],sep="\n",flush=True)
    (out/"result.json").write_text(json.dumps(summary,indent=2),"utf8")

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("engine","cache","out"):p.add_argument("--"+name,type=lambda s:Path(s).resolve(),required=True)
    run(**vars(p.parse_args()))
