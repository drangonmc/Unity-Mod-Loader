"""Original Forge drawer controller, original NeoForge inventory connector, and two hidden Minecraft clients."""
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
    baseline=json.loads((o.base/"result.json").read_bytes())
    matrix=json.loads((o.base/"matrix.json").read_bytes())
    o.out.mkdir(parents=True,exist_ok=True)
    game=o.out/"instance";srv=game/"server"
    engine=next(o.build.glob("unity-loader*.jar"))
    if not srv.exists():
        o.author=[]
        copied=mixed.setup(o,{"matrix":matrix},game)
        assert copied==matrix and [len(matrix[k]) for k in ("server",*players)]==[108,116,116]
        old_driver=srv/"plugins/transfer-probe.jar"
        assert acceptance.digest(old_driver)==baseline["observer"];old_driver.unlink()
        assert {f.name:acceptance.digest(f,"sha512") for f in (srv/"plugins").glob("*.jar")}==baseline["plugins"]
        (o.out/"matrix.json").write_text(json.dumps(copied,indent=2))
    for who in players:shutil.copy2(o.build/"unity-client-witness.jar",game/who/"unity-mods/unity-client-witness.jar")
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(o.out/("probe-"+str(time.time_ns())),[HERE/"NetworkProbe.java"],[engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],
        {"plugin.yml":"name: NetworkProbe\nversion: '1'\nmain: qa.review66.NetworkProbe\napi-version: '26.2'\ncommands: {network66: {}}\n"},"network-probe.jar")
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
    result={"engine":acceptance.digest(engine),"observer":acceptance.digest(plugin),"plugins":baseline["plugins"],"runs":{}}
    for phase in ("fresh","restart"):
        s=acceptance.Server(srv,phase,engine,bundle,o.cache,args)
        try:
            s.expect("Standalone ready",300)
            s.send("forceload add 0 0 32 32")
            if phase=="fresh":
                s.send("fill 0 200 0 32 200 31 stone");s.send("fill 16 201 9 27 201 11 air")
                for x,name in [(17,"storagedrawers:oak_full_drawers_1"),(18,"storagedrawers:oak_trim"),(19,"storagedrawers:controller"),(20,"toms_storage:inventory_connector"),(26,"minecraft:barrel"),(25,"toms_storage:inventory_connector")]:
                    s.send(f"setblock {x} 201 10 {name}","Changed the block")
                s.send("minecraft:item replace block 26 201 10 container.4 with emerald 4","Replaced")
                time.sleep(5)
                s.send("network66 seed","U66 seed actor=CONSOLE drawer=1 controller=1 network=0",20)
                s.send("network66 contracts","U66 contracts actor=CONSOLE drawer=1 controller=1 network=0",20)
            with contextlib.ExitStack() as group:
                def connect(n,phase):
                    w=content.Window(o.cache/"client-home",game/n,phase+n,port,engine,n)
                    group.callback(lambda:exited(w) if w.process.poll() is None else None)
                    st=w.act("status",timeout=235)
                    assert st["remote"] and not st["visible"] and st["gpu"]
                    return w
                wins=[connect(n,phase) for n in players]
                row={"views":{},"gpu":{n:w.act("status")["gpu"] for n,w in zip(players,wins)}}
                def op(who,action,marker=None):
                    wins[who].act("qaCommand",cmd="network66 "+action)
                    return s.expect(marker or ("U66 "+action+" actor="+players[who]),16)
                def observe(stage,drawer,barrel):
                    line=s.send("network66 counts",f"U66 counts actor=CONSOLE drawer={drawer} controller={drawer} network={barrel}",20)
                    views=[]
                    for n,w in zip(players,wins):
                        tp(s,w,n,26.5,201,8.4)
                        st=eventually(lambda:w.act("qaTransferState",x=26,y=201,z=10),lambda v:"minecraft:barrel" in v["state"],12)
                        actual=view(w,26,201,10,"minecraft:diamond_pickaxe");assert actual==barrel,(stage,n,actual)
                        state=eventually(lambda:w.act("qaTransferState",x=17,y=201,z=10),lambda v:"storagedrawers:" in v.get("nbt","") and ("minecraft:diamond_pickaxe" in v["nbt"])==bool(drawer),15)
                        if drawer:assert "Count:1," in state["nbt"] and '"minecraft:damage":17' in state["nbt"]
                        views.append({"player":n,"drawer":state["nbt"],"barrel":actual})
                    row["views"][stage]={"server":line,"clients":views}
                if phase=="fresh":
                    for n,item in zip(players,("gold_ingot","iron_ingot")):
                        s.send("minecraft:gamemode survival "+n);s.send("minecraft:clear "+n);s.send(f"minecraft:give {n} {item} 3")
                    observe("seed",1,0)
                    for stage,a,d,n in (("chain-abort",0,1,0),("chain-forward",0,0,1),("chain-reverse",1,1,0)):
                        op(a,stage);observe(stage,d,n)
                    op(0,"abort-forward");observe("forward-abort",1,0)
                    tp(s,wins[1],"VolumeB",18.5,201,8.4)
                    op(0,"hold-forward")
                    wins[1].act("qaMine",x=18,y=201,z=10,slot=7,maxTicks=240)
                    eventually(lambda:wins[1].act("qaBlock",x=18,y=201,z=10),lambda v:v["id"]=="minecraft:air",12)
                    op(0,"finish","U66_FINISH Inventory network topology changed")
                    s.send("setblock 18 201 10 storagedrawers:oak_trim","Changed the block")
                    time.sleep(5);observe("link-removed-and-restored",1,0)
                    op(0,"hold-forward")
                    s.send("minecraft:kick VolumeA network-delivery-test","Kicked VolumeA",20)
                    s.expect("VolumeA left the game",20)
                    op(1,"finish","U66_FINISH Transfer initiator disconnected")
                    exited(wins[0]);wins[0]=connect("VolumeA","reconnect");observe("disconnect",1,0)
                    op(0,"commit-forward");observe("forward",0,1)
                    op(1,"abort-reverse");observe("reverse-abort",0,1)
                    # Open first so that the rival's subsequent action changes inventory only.
                    w=wins[1];tp(s,w,"VolumeB",26.5,201,8.4);w.act("menuOpen",x=26,y=201,z=10,handSlot=7)
                    op(0,"hold-reverse")
                    w.act("menuClick",index=0,button=0);w.act("menuClick",index=0,inventory=2,button=0)
                    got=eventually(lambda:w.act("qaPlayer")["bag"],lambda bag:bag.get("2")=="minecraft:diamond_pickaxe*1@17",12)
                    # The independent menu packet must have reached the authoritative player inventory.
                    receipt=s.send("data get entity VolumeB Inventory","following entity data:")
                    assert "minecraft:diamond_pickaxe" in receipt and "minecraft:damage" in receipt
                    op(0,"finish","U66_FINISH Item transfer route or stock changed before commit")
                    w.act("menuClose");observe("competitor-kept-item",0,0)
                    row["competitor"]={"bag":got,"server":receipt}
                    tp(s,w,"VolumeB",26.5,201,8.4);w.act("menuOpen",x=26,y=201,z=10,handSlot=7)
                    w.act("menuClick",index=0,inventory=2,button=0);w.act("menuClick",index=0,button=0);w.act("menuClose")
                    op(1,"hold-reverse");op(1,"finish","U66_FINISH committed")
                    observe("reverse",1,0)

                else:observe("restored",1,0)
                row["bags"]={n:w.act("qaPlayer")["bag"] for n,w in zip(players,wins)}
                row["serverInventory"]={n:re.sub(r"\x1b\[[0-9;]*m","",s.send("data get entity "+n+" Inventory","following entity data:")).split("following entity data:",1)[1].strip() for n in players}
                row["machineNbt"]={str(x):s.send(f"data get block {x} 201 10","following block data:").split("following block data:",1)[1].strip() for x in (17,19,25,26)}
                if phase=="restart":
                    for k in ("bags","serverInventory"):assert row[k]==result["runs"]["fresh"][k],k
                result["runs"][phase]=row
            s.send("save-all flush","Saved the game",120)
        finally:s.close()
        (o.out/(phase+".json")).write_text(json.dumps(result["runs"][phase],indent=2))
    (o.out/"result.json").write_text(json.dumps(result,indent=2))
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("build","cache","eula","base","out","metadata"):
        p.add_argument("--"+name,type=Path,required=True)

    run(p.parse_args())
