"""Exercise sign changes and redstone in an isolated, no-client 26.2 server."""
import argparse, json, os, re, shutil, sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import compile_jar, acceptance

def run(o):
    out=o.out
    out.mkdir(parents=True,exist_ok=True)
    os.environ.update(TEMP=str(out),TMP=str(out),JAVA_TOOL_OPTIONS="-Djava.io.tmpdir="+str(out)+" -XX:-UsePerfData")
    server=out/"instance"
    plugins=server/"plugins"
    plugins.mkdir(parents=True)
    deps=[o.engine,*sorted((ROOT/"standalone/vendor/bukkit").glob("*.jar")),o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(out/"probe",[HERE/"FabricSignProbe.java"],deps,{"plugin.yml":"name: SignProbe\nversion: '1'\nmain: qa.release100.FabricSignProbe\napi-version: '26.2'\ncommands: {signprobe: {}}\n"},"signprobe.jar")
    shutil.copy2(plugin,plugins/plugin.name)
    shutil.copy2(o.eula,server/"eula.txt")
    (server/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\ngenerator-settings=" + '{"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}' + "\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\ndifficulty=peaceful\n")
    acceptance.EVIDENCE=out
    bundle=o.cache/"mojang-server-26.2.jar"
    args=["java","-Xmx1600m","-XX:ActiveProcessorCount=3","-Djava.io.tmpdir="+str(out),"-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    s=acceptance.Server(server,"signals",o.engine,bundle,o.cache,args)
    try:
        s.expect("Standalone ready",180)
        s.send("forceload add 0 0 15 15")
        s.send("fill 0 200 0 15 200 15 stone","filled",15)
        for x,name in [(2,"oak_sign"),(5,"lever[face=floor]"),(9,"redstone_wire")]:
            s.send(f"setblock {x} 201 2 {name}","Changed the block",15)
        result=s.send("signprobe","SIGN_POWER_(OK|FAILURE)",20)
        assert "SIGN_POWER_OK" in result,result
        s.send("save-all flush","Saved the game",75)
    finally:s.close()
    trace={"engine":acceptance.digest(o.engine),"plugin":acceptance.digest(plugin),"result":result,"syntheticServerPlayer":True}
    (out/"result.json").write_text(json.dumps(trace,indent=2,ensure_ascii=False),"utf8")
    print(result)

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("cache","engine","eula","out"):p.add_argument("--"+key,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
