"""Exercise the bundled lightweight lookups on a real server without the full Fabric API."""
import argparse, contextlib, hashlib, json, os, re, shutil, socket, sys, time, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import compile_jar, acceptance
from gameplay import eventually
from dual import exited
import content

players=("VolumeA","VolumeB")
def run(o):
    o.out.mkdir(parents=True,exist_ok=True)
    game=o.out/"instance";srv=game/"server"
    engine=next(o.build.glob("unity-loader*.jar"))
    sdk_engine=next(o.sdk_build.glob("unity-loader*.jar")) if o.sdk_build else engine
    (srv/"plugins").mkdir(parents=True)
    shutil.copy2(o.eula,srv/"eula.txt")
    for n in players:
        (game/n/"unity-mods").mkdir(parents=True)
        shutil.copy2(o.base/"instance"/n/"options.txt",game/n/"options.txt")
    author,=(o.corpus/"fabric").glob("011-*.jar")
    for role in ("server",*players):
        location=game/role/"mods";location.mkdir(exist_ok=True)
        shutil.copy2(author,location/author.name)
        assert acceptance.digest(location/author.name)==acceptance.digest(author)
    for who in players:shutil.copy2((o.sdk_build or o.build)/"unity-client-witness.jar",game/who/"unity-mods/unity-client-witness.jar")
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(o.out/("probe-"+str(time.time_ns())),[HERE/"LightApiLive.java",HERE/"Api72.java",HERE/"InteractionLive.java",HERE/"LightTransfer.java",HERE/"WorldLive.java"],[sdk_engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],
        {"plugin.yml":"name: LightApiLive\nversion: '1'\nmain: qa.release100.LightApiLive\napi-version: '26.2'\ncommands: {light71: {}}\n"},"light-probe.jar")
    shutil.copy2(plugin,srv/"plugins"/plugin.name)
    with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
    (srv/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\ndifficulty=peaceful\nlevel-type=minecraft:flat\ngenerator-settings=" + '{"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}' + "\nview-distance=3\nsimulation-distance=3\ngenerate-structures=false\n")
    bundle=o.cache/"mojang-server-26.2.jar"
    args=["java","-XX:ActiveProcessorCount=4","-Xmx2700m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-Dmc.unity.pluginsDir="+str(srv/"plugins"),"-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    # Keep all JVM temporary files on the requested drive, including graphical clients.
    tmp=o.out.parent.parent/"tmp"
    os.environ["UNITY_FIXTURE_REGISTRY_QA"]="true"
    original_env=content.clean_env
    def java_env():
        env=original_env()
        env["JAVA_TOOL_OPTIONS"]="-Djava.io.tmpdir="+str(tmp)+" -Dmc.unity.registryQA=true -XX:-UsePerfData"
        env.update(TEMP=str(tmp),TMP=str(tmp))
        return env
    content.clean_env=java_env
    acceptance.clean_env=java_env
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    result={"author":{author.name:acceptance.digest(author)},"engine":acceptance.digest(engine),"observer":acceptance.digest(plugin),"players":{}}
    s=acceptance.Server(srv,"light",engine,bundle,o.cache,args)
    try:
        s.expect("Standalone ready",200)
        s.send("forceload add 0 0 32 32")
        s.send("fill 0 200 0 31 200 31 stone","filled")
        result["cache"]=s.send("light71 init","LIGHT71 cache miss create side replace remove PASS",16)
        with contextlib.ExitStack() as group:
            for i,name in enumerate(players):
                w=content.Window(o.cache/"client-home",game/name,"light"+name,port,engine,name)
                group.callback(exited,w)
                status=w.act("status",timeout=220)
                assert status["remote"] and not status["visible"] and status["gpu"]
                x=10+3*i
                s.send(f"tp {name} {x}.0 201.0 10.0 0 0","Teleported",12)
                eventually(lambda:w.act("qaPlayer"),lambda v:abs(v["x"]-x)<.05 and abs(v["y"]-201)<.05 and abs(v["z"]-10)<.05,16)
                result["players"][name]=dict(remote=status["remote"],visible=status["visible"],gpu=status["gpu"])
                time.sleep(1.0)
                result["player"+str(i+1)]=s.send("light71 "+str(i+1),"LIGHT71 live="+str(i+1)+" PASS",15)
            for text in ("unity72-red","unity72-orange","unity72-green"):
                w.act("qaChat",text=text)
                time.sleep(.45)
            log=o.out/"lightVolumeA-client.log"
            def chat():
                return [l for l in log.read_text("utf8",errors="replace").splitlines() if "[CHAT]" in l and "unity72-" in l]
            eventually(chat,lambda lines:any("unity72-delivered" in l for l in lines),18)
            result["chat"]=chat()
            assert len(result["chat"])==1 and "unity72-delivered" in result["chat"][0],result["chat"]
        result["empty"]=s.send("light71 0","LIGHT71 live=0 PASS",15)
        s.send("reload",r"Reloading!",30)
        s.expect(r"Loaded [0-9]+ recipes",60)
        s.send("save-all flush","Saved the game",120)
        result["reloaded"]=s.send("light71 persistence",r"U100_RELOAD .* PASS",18)
    finally:s.close()
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("build","cache","eula","base","out","metadata","corpus"):
        p.add_argument("--"+name,type=Path,required=True)

    p.add_argument("--sdk-build",type=Path)
    run(p.parse_args())
