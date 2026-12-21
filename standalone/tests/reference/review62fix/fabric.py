"""Run identical Fabric block-break listeners under Knot, standalone light, and standalone full."""
import argparse
import json
import os
import shutil
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import compile_jar, acceptance

def run(o):
    o.out.mkdir(parents=True)
    control=json.loads((o.reference/"result.json").read_bytes())
    libraries=[]
    for n,sha in control["nativeLibraries"].items():
        jar=o.reference/n
        assert acceptance.digest(jar)==sha
        libraries.append(jar)
    gamejar=o.cache/"versions/26.2/server-26.2.jar"
    mojang=[gamejar,*sorted((o.cache/"libraries").rglob("*.jar"))]
    modules=sorted(o.reference.glob("fabric-*.jar"))
    mod=compile_jar(o.out/"compile",[HERE/"BreakProbe.java"],[*libraries,*modules,*mojang],
        {"fabric.mod.json":json.dumps({"schemaVersion":1,"id":"breakprobe","version":"1","entrypoints":{"main":["qa.review62.BreakProbe"]}})},"breakprobe.jar")
    api=HERE.parents[2]/"vendor/fabric-api-0.161.0+26.2.jar"
    result={"engine":acceptance.digest(o.engine),"fixture":acceptance.digest(mod),"hosts":{}}
    for host in ("light","knot","full"):
        game=o.out/host;mods=game/"mods";mods.mkdir(parents=True)
        shutil.copy2(mod,mods/mod.name)
        if host!="light":shutil.copy2(api,mods/api.name)
        shutil.copy2(o.eula,game/"eula.txt")
        (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        bundle=o.cache/"mojang-server-26.2.jar"
        args=["java","-XX:ActiveProcessorCount=3","-Xmx1500m","-Dstdout.encoding=UTF-8"]
        if host=="knot":args+=["-Dfabric.gameJarPath="+str(gamejar),"-cp",os.pathsep.join(map(str,[*libraries,*mojang])),"net.fabricmc.loader.impl.launch.knot.KnotServer","nogui"]
        else:args+=["-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
        acceptance.EVIDENCE=game
        server=acceptance.Server(game,"break",o.engine,bundle,o.cache,args)
        try:line=server.expect("BREAK62 first,canceled,first,second,after swordDenied=true bus=",140)
        finally:server.close()
        impl=line.split(" bus=",1)[1].strip()
        assert ("PlayerBlockBreakEvents$" in impl)==(host=="light"),(host,impl)
        result["hosts"][host]={"class":impl,"callbacks":"first,canceled,first,second,after","logSHA256":acceptance.digest(game/"break.log")}
        (o.out/"observations.json").write_text(json.dumps(result,indent=2),"utf8")
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("engine","cache","eula","out","reference"):p.add_argument("--"+k,required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())
