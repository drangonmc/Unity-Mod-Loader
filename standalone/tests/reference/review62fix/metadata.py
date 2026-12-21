"""Compare upstream Fabric predicates, negative metadata, CLI diagnostics and resource-pack discovery."""
import argparse
import json
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import acceptance, compile_jar

def run(o):
    o.out.mkdir(parents=True)
    result={"engine":acceptance.digest(o.engine),"cases":{}}
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    def java(key,args,cwd=o.out):
        with (o.out/(key+".log")).open("wb") as f:
            p=subprocess.run(["java","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8",*args],cwd=cwd,stdout=f,stderr=subprocess.STDOUT,timeout=130)
        return p.returncode,(o.out/(key+".log")).read_text("utf8",errors="replace")
    for flag in ["--server-jar","--runtime-dir"]:
        code,out=java(flag[2:],["-jar",o.engine,flag])
        assert code and "Expected a path after "+flag in out and "ArrayIndexOutOfBoundsException" not in out
    with zipfile.ZipFile(o.engine) as jar:
        path=next(n for n in jar.namelist() if n.endswith("default-server.properties"))
        properties=dict(l.split("=",1) for l in jar.read(path).decode().splitlines() if "=" in l)
        assert properties["server-ip"]=="" and properties["server-port"]=="25565" and "Alpha" not in properties["motd"]
    code,out=java("diagnostics",["-jar",o.engine,"--diagnose"])
    assert code==0
    reports=[o.out/"unity-diagnostics.txt"]
    assert any(result["engine"][:16] in p.read_text("utf8",errors="replace") for p in reports),reports
    fixture=compile_jar(o.out/"predicate",[HERE/"MetadataControl.java"],[o.fabric],{},"compare.jar")
    observations=[]
    for label,platform in (("native",o.fabric),("unity",o.engine)):
        code,out=java("predicates-"+label,["-cp",os.pathsep.join(map(str,[fixture,platform,*libs])),"MetadataControl",*(["unity"] if label=="unity" else [])])
        assert code==0,out
        observations.append([l for l in out.splitlines() if "\t" in l])
    assert len(observations[0])==6 and observations[0]==observations[1]
    result["cases"]["versions"]=observations[0]
    def mod(mods,name,metadata,files=None):
        with zipfile.ZipFile(mods/(name+".jar"),"w")as z:
            z.writestr("fabric.mod.json",json.dumps(dict(schemaVersion=1,id=name,version="1.3.0",**metadata)))
            for n,content in (files or {}).items():z.writestr(n,content)
    bundle=o.cache/"mojang-server-26.2.jar"
    for label,relation,version,expect in [("reject","breaks","<2","incompatible"),("warn","conflicts","<2","discouraged"),("nonmatch","breaks",">=2","")]:
        game=o.out/label;mods=game/"mods";mods.mkdir(parents=True)
        mod(mods,"reviewrule",{relation:{"reviewtarget":version}})
        mod(mods,"reviewtarget",{},{"assets/minecraft/lang/review.json":"{}"})
        shutil.copy2(o.eula,game/"eula.txt")
        (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        if label=="reject":
            code,out=java(label,["-jar",o.engine,"--server-jar",bundle,"--runtime-dir",o.cache,"nogui"],game)
            assert code and "reviewrule" in out and "reviewtarget" in out and expect in out and "Standalone ready" not in out
        else:
            acceptance.EVIDENCE=game
            s=acceptance.Server(game,"load",o.engine,bundle,o.cache)
            try:
                s.expect("Standalone ready",100)
                s.send("datapack list enabled","unity/reviewtarget")
            finally:s.close()
            out=(game/"load.log").read_text("utf8",errors="replace")
            assert (not expect or expect in out)
        result["cases"][label]=True
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("engine","out","fabric","eula","cache"):p.add_argument("--"+k,required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())
