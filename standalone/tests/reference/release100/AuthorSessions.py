"""Isolated author distributions. The support JAR reads game state and never supplies an API."""
import argparse,contextlib,hashlib,json,os,shutil,socket,sys,time
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import acceptance
from dual import exited
import content
from gameplay import eventually

def sha(path):
    with path.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()

def run(o):
    engine,=o.build.glob("unity-loader*.jar")
    game=o.out/"instance"
    server=game/"server"
    srvmods=server/"mods"
    srvmods.mkdir(parents=True)
    shutil.copyfile(o.eula,server/"eula.txt")
    result={"engine":sha(engine),"mode":o.profile,"roles":{},"joined":{}}
    def install(folder,files):
        folder.mkdir(parents=True,exist_ok=True)
        for item in files:
            target=folder/item.name
            if target.exists():raise ValueError("Duplicate "+str(item.name))
            shutil.copyfile(item,target)
            assert sha(item)==sha(target)
        result["roles"][folder.parent.name]={item.name:sha(item)for item in files}
    args=[]
    if o.profile=="sodium":
        args=[next((o.corpus/"fabric").glob(k+"-*.jar")) for k in ("002","015")]
        if o.umbrella:args.append(HERE.parents[2]/"vendor/fabric-api-0.161.0+26.2.jar")
        # Server and client both use the official API. The rendering jars remain client-only.
        install(srvmods,[HERE.parents[2]/"vendor/fabric-api-0.161.0+26.2.jar"])
    elif o.profile in ("lithium","architecture","animation"):
        index={"lithium":"006","architecture":"011","animation":"022"}[o.profile]
        args=[next((o.corpus/"neoforge").glob(index+"-*.jar"))]
        install(srvmods,args)
    elif o.profile=="small":
        args=[next((o.corpus/platform).glob(key+"-*.jar")) for platform,key in (("fabric","034"),("forge","035"),("neoforge","038"))]
        install(srvmods,args)
    players=("VolumeA","VolumeB")[:o.count]
    for player in players:
        home=game/player
        install(home/"mods",args)
        shutil.copyfile(o.base/"instance"/player/"options.txt",home/"options.txt")
        (home/"unity-mods").mkdir(exist_ok=True)
        shutil.copyfile(o.sdk_build/"unity-client-witness.jar",home/"unity-mods/unity-client-witness.jar")
    def write():
        (o.out/"result.json").write_text(json.dumps(result,indent=2)+"\n","utf8")
    write()
    with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
    (server/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\ndifficulty=peaceful\nview-distance=3\nsimulation-distance=3\ngenerate-structures=false\npause-when-empty-seconds=0\n")
    bundle=o.cache/"mojang-server-26.2.jar"
    tmp=o.out.parent.parent/"tmp"
    tmp.mkdir(exist_ok=True)
    os.environ["UNITY_FIXTURE_REGISTRY_QA"]="true"
    original_env=content.clean_env
    def java_env():
        env=original_env()
        env.update(TEMP=str(tmp),TMP=str(tmp),JAVA_TOOL_OPTIONS="-Djava.io.tmpdir="+str(tmp)+" -XX:-UsePerfData -Dmc.unity.registryQA=true -XX:ActiveProcessorCount=5")
        return env
    content.clean_env=java_env
    acceptance.clean_env=java_env
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    for phase in (["fresh","restart"] if o.restart else ["fresh"]):
        result["joined"][phase]={}
        command=["java","-Xmx2000m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
        s=acceptance.Server(server,phase,engine,bundle,o.cache,command)
        try:
            s.expect("Standalone ready",250)
            s.send("forceload add 0 0 16 16")
            if phase=="fresh":
                s.send("fill 0 237 0 16 237 16 stone","filled",20)
                s.send("setblock 7 238 7 gold_block","Changed the block")
            with contextlib.ExitStack()as stack:
                for player in players:
                    w=content.Window(o.cache/"client-home",game/player,phase+player,port,engine,player)
                    stack.callback(lambda win=w:exited(win) if win.process.poll() is None else None)
                    status=w.act("status",timeout=280)
                    assert status["remote"] and not status["visible"] and status["gpu"]
                    s.send("tp "+player+" 7.5 238 5.5 0 0","Teleported")
                    state=eventually(lambda:w.act("qaBlock",x=7,y=238,z=7),lambda v:v["id"]=="minecraft:gold_block",24)
                    receipt={k:status[k] for k in ("remote","gpu","visible")}
                    receipt["probeBlock"]=w.act("qaBlock",x=7,y=238,z=7)["id"]
                    result["joined"][phase][player]=receipt
                    write()
                s.send("save-all flush","Saved the game",120)
        finally:s.close()
        assert "Standalone stopped" in (o.out/(phase+".log")).read_text("utf8",errors="replace")
    result["complete"]=True
    write()
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("build","sdk-build","cache","eula","base","out","corpus"):p.add_argument("--"+name,type=Path,required=True)
    p.add_argument("--profile",choices=["sodium","lithium","small","architecture","animation"],required=True)
    p.add_argument("--count",type=int,choices=(1,2),default=1)
    p.add_argument("--restart",action="store_true")
    p.add_argument("--umbrella",action="store_true")
    run(p.parse_args())