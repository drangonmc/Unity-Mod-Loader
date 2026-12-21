"""Original Forge provider, original NeoForge cabinet, and two hidden Minecraft clients."""
import argparse, contextlib, hashlib, json, os, re, shutil, socket, sys, time, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import compile_jar, acceptance
from mining61 import mixed
from review64.session import look, tp, view, blockCount
from gameplay import eventually
from dual import exited
import content

players=("VolumeA","VolumeB")
def run(o):
    old=json.loads((o.base/"result.json").read_bytes())
    o.out.mkdir(parents=True,exist_ok=True)
    game=o.out/"instance"; srv=game/"server"
    engine=next(o.build.glob("unity-loader*.jar"))
    provider=json.loads(o.metadata.read_bytes())["files"]
    assert any(f["hashes"]["sha512"]==acceptance.digest(o.author[0],"sha512") for f in provider)
    if not srv.exists():
        matrix=mixed.setup(o,old,game)
        assert len(matrix["server"])==108 and len(old["plugins"])==18
        assert all(any("toms_storage" in f.lower() or "tomsstorage" in f.lower() for f in entries) for entries in matrix.values())
        assert all("machines.jar" not in entries for entries in matrix.values())
        (o.out/"matrix.json").write_text(json.dumps(matrix,indent=2))
    for who in players:shutil.copy2(o.build/"unity-client-witness.jar",game/who/"unity-mods/unity-client-witness.jar")
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(o.out/("probe-"+str(time.time_ns())),[HERE/"TransferProbe.java"],[engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],
        {"plugin.yml":"name: NativeTransferProbe\nversion: '1'\nmain: qa.review65.TransferProbe\napi-version: '26.2'\ncommands: {transfer65: {}}\n"},"transfer-probe.jar")
    shutil.copy2(plugin,srv/"plugins"/plugin.name)
    with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
    (srv/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\nlevel-type=minecraft:flat\nview-distance=3\nsimulation-distance=3\ngenerate-structures=false\n")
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
    result={"engine":acceptance.digest(engine),"observer":acceptance.digest(plugin),"plugins":old["plugins"],"runs":{}}
    for phase in ("fresh","restart"):
        s=acceptance.Server(srv,phase,engine,bundle,o.cache,args)
        try:
            s.expect("Standalone ready",300)
            s.send("forceload add 0 0 32 32")
            if phase=="fresh":
                s.send("fill 0 200 0 31 200 31 stone");s.send("fill 15 201 8 21 202 12 air")
                s.send("setblock 17 201 10 storagedrawers:oak_full_drawers_1")
                s.send("setblock 20 201 10 toms_storage:filing_cabinet")
                s.send("transfer65 seed","U65_OK seed drawer=1 cabinet=0 drawerDamage=17",15)
            else:s.send("transfer65 counts","U65_OK counts drawer=1 cabinet=0 drawerDamage=17",15)
            with contextlib.ExitStack() as group:
                wins=[]
                for name in players:
                    w=content.Window(o.cache/"client-home",game/name,phase+name,port,engine,name)
                    group.callback(exited,w);status=w.act("status",timeout=240)
                    assert status["remote"] and not status["visible"] and status["gpu"],status
                    wins.append(w)
                row={"views":{},"gpu":{n:w.act("status")["gpu"] for n,w in zip(players,wins)}}
                def observe(stage,in_drawer):
                    views=[]
                    for name,w in zip(players,wins):
                        count=look(s,w,name,20,201,10,"minecraft:diamond_pickaxe")
                        assert count==1-in_drawer,(stage,name,count)
                        tp(s,w,name,17.5,201,8.4)
                        def drawer():return w.act("qaTransferState",x=17,y=201,z=10)
                        native=eventually(drawer,lambda r:("minecraft:diamond_pickaxe" in r.get("nbt",""))==bool(in_drawer) and "storagedrawers:" in r.get("nbt",""),15)
                        if in_drawer:
                            assert "Count:1," in native["nbt"] and '"minecraft:damage":17' in native["nbt"],native
                        views.append({"player":name,"cabinetCount":count,"drawer":native})
                    row["views"][stage]=views
                if phase=="fresh":
                    for name,item in zip(players,("gold_ingot","iron_ingot")):
                        s.send("minecraft:gamemode survival "+name)
                        s.send("minecraft:clear "+name)
                        s.send(f"minecraft:give {name} minecraft:{item} 3")
                    observe("seed",1)
                    s.send("transfer65 conflict","U65_OK conflict drawer=1 cabinet=0",15)
                    for actor,direction,count in ((0,"forward-abort",1),(0,"forward-commit",0),
                                                  (1,"reverse-abort",0),(1,"reverse-commit",1)):
                        wins[actor].act("qaCommand",cmd="transfer65 "+direction)
                        s.expect("U65_OK "+direction,15)
                        observe(direction,count)
                    s.send("setblock 17 200 10 hopper[facing=east]")
                    s.expect("U65_HOPPER_CANCELLED",20);time.sleep(.75)
                    s.send("transfer65 cancelled","U65_OK cancelled drawer=1 cabinet=0",15)
                    assert blockCount(s,17,200,10)==0
                    observe("hopper-cancelled",1)
                    # Expose the north face of the hopper below the drawer. The game checks line of sight.
                    s.send("fill 16 199 6 18 199 9 stone")
                    s.send("fill 16 200 6 18 200 9 air")
                    row["hopperViews"]=[]
                    for n,w in zip(players,wins):
                        tp(s,w,n,17.5,200,8.4)
                        row["hopperViews"].append(view(w,17,200,10,"minecraft:diamond_pickaxe"))
                    assert row["hopperViews"]==[0,0]
                    row["deniedHopper"]=0
                else:
                    observe("restored",1)
                    assert blockCount(s,17,200,10)==0
                row["bags"]={n:w.act("qaPlayer")["bag"] for n,w in zip(players,wins)}
                row["serverInventory"]={n:re.sub(r"\x1b\[[0-9;]*m","",s.send("data get entity "+n+" Inventory","following entity data:")).split("following entity data:",1)[1].strip() for n in players}
                row["machineNbt"]={str(x):s.send(f"data get block {x} 201 10","following block data:").split("following block data:",1)[1].strip() for x in (17,20)}
                if phase=="restart":
                    for k in ("bags","serverInventory","machineNbt"):assert row[k]==result["runs"]["fresh"][k],k
                result["runs"][phase]=row
            s.send("save-all flush","Saved the game",120)
        finally:s.close()
        (o.out/(phase+".json")).write_text(json.dumps(result["runs"][phase],indent=2))
    (o.out/"result.json").write_text(json.dumps(result,indent=2))
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("build","cache","eula","base","out","metadata"):
        p.add_argument("--"+name,type=Path,required=True)
    p.add_argument("--author",type=Path,nargs=1,required=True)
    run(p.parse_args())
