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
        old_driver=srv/"plugins/bulk-probe.jar"
        assert acceptance.digest(old_driver)==baseline["observer"];old_driver.unlink()
        assert {f.name:acceptance.digest(f,"sha512") for f in (srv/"plugins").glob("*.jar")}==baseline["plugins"]
        (o.out/"matrix.json").write_text(json.dumps(copied,indent=2))
    for who in players:shutil.copy2(o.build/"unity-client-witness.jar",game/who/"unity-mods/unity-client-witness.jar")
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(o.out/("probe-"+str(time.time_ns())),[HERE/"MixedProbe.java"],[engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],
        {"plugin.yml":"name: MixedProbe\nversion: '1'\nmain: qa.review68.MixedProbe\napi-version: '26.2'\ncommands: {mixed68: {}}\n"},"mixed-probe.jar")
    shutil.copy2(plugin,srv/"plugins"/plugin.name)
    with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
    (srv/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\ndifficulty=peaceful\nlevel-type=minecraft:flat\nview-distance=3\nsimulation-distance=3\ngenerate-structures=false\n")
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
                for slot in range(1,27):
                    s.send(f"minecraft:item replace block 26 201 10 container.{slot} with cobblestone 64","Replaced")
                s.send("setblock 29 201 13 dirt","Changed the block")
                time.sleep(5)
                s.send("mixed68 seed","U68 seed actor=CONSOLE amount=0 drawer=64 controller=64 barrel=0",20)
            with contextlib.ExitStack() as group:
                statuses={}
                def connect(n,phase):
                    w=content.Window(o.cache/"client-home",game/n,phase+n,port,engine,n)
                    group.callback(lambda:exited(w) if w.process.poll() is None else None)
                    st=w.act("status",timeout=235)
                    assert st["remote"] and not st["visible"] and st["gpu"]
                    statuses[n]={"remote":st["remote"],"visible":st["visible"],"gpu":st["gpu"]}
                    return w
                wins=[connect(n,phase) for n in players]
                row={"views":{},"login":statuses,"gpu":{n:statuses[n]["gpu"] for n in players}}
                def op(who,action,amount=0,reason=None):
                    wins[who].act("qaCommand",cmd="mixed68 "+action)
                    if reason:s.expect("U68_REFUSED "+reason,15)
                    line=s.expect(f"U68 {action} actor={players[who]} amount={amount} ",16)
                    row.setdefault("operations",[]).append({"action":action,"movedOrQuoted":amount,"actor":players[who],"refusal":reason,"receipt":line})
                def observe(stage,drawer,barrel):
                    line=s.send("mixed68 counts",f"U68 counts actor=CONSOLE amount=0 drawer={drawer} controller={drawer} barrel={barrel}",20)
                    views=[]
                    for n,w in zip(players,wins):
                        tp(s,w,n,26.5,201,8.4)
                        eventually(lambda:w.act("qaTransferState",x=26,y=201,z=10),lambda v:"minecraft:barrel" in v["state"],12)
                        actual=view(w,26,201,10,"minecraft:amethyst_shard");assert actual==barrel,(stage,n,actual)
                        def ready(v):
                            t=v.get("nbt","")
                            return "storagedrawers:" in t and ("minecraft:amethyst_shard" in t)==bool(drawer) and (not drawer or re.search(r"\bCount:"+str(drawer)+r"\b",t))
                        state=eventually(lambda:w.act("qaTransferState",x=17,y=201,z=10),ready,16)
                        views.append({"player":n,"drawer":drawer,"drawerNbt":state["nbt"],"barrel":actual})
                    row["views"][stage]={"server":line,"clients":views}
                def bag(w,slot,count):
                    return eventually(lambda:w.act("qaPlayer")["bag"],lambda v:v.get(str(slot))==f"minecraft:amethyst_shard*{count}@0",14)
                def open_barrel(n,w):
                    tp(s,w,n,26.5,201,8.4);w.act("menuOpen",x=26,y=201,z=10,handSlot=7)
                if phase=="fresh":
                    for n,item in zip(players,("gold_ingot","iron_ingot")):
                        s.send("minecraft:gamemode survival "+n);s.send("minecraft:clear "+n);s.send(f"minecraft:give {n} {item} 3")
                    s.send("minecraft:item replace entity VolumeB hotbar.2 with amethyst_shard 57","Replaced");bag(wins[1],2,57)
                    observe("seed",64,0)
                    op(0,"external-change");observe("foreign-conflict",64,0)
                    op(0,"chain-pull",64);row["chainBag"]=bag(wins[0],3,64);observe("forge-call-extract",0,0)
                    op(0,"chain-push",64);observe("forge-call-insert",64,0)
                    op(0,"inner-abort-forward",64);observe("child-abort",64,0)
                    op(0,"outer-abort-forward",64);observe("parent-abort",64,0)
                    op(0,"split-forward",64);observe("split-commit",0,64)
                    op(1,"inner-abort-reverse",64);observe("reverse-child-abort",0,64)
                    op(1,"outer-abort-reverse",64);observe("reverse-parent-abort",0,64)
                    op(1,"reverse",64);observe("reverse-commit",64,0)
                    op(0,"forward",64);observe("standard-move",0,64)
                    receipt=s.send("mixed68 fill-forge","U68 fill-forge actor=CONSOLE amount=",20)
                    added=int(re.search(r"amount=(\d+)",receipt)[1]);row["forgeFixture"]=added
                    observe("forge-seven-free",added,64)
                    op(1,"outer-abort-reverse",7);observe("forge-partial-rollback",added,64)
                    op(1,"reverse",7);observe("forge-limited",added+7,57)
                    s.send("mixed68 remove-fixture",f"U68 remove-fixture actor=CONSOLE amount={added} drawer=7",20)
                    observe("fixture-returned",7,57);op(0,"forward",7);observe("before-full-reverse",0,64)
                    op(1,"reverse",64);observe("standard-stacking",64,0)
                    op(0,"hold-forward",64);op(0,"abort");observe("aborted",64,0)
                    tp(s,wins[1],"VolumeB",29.5,201,11.4)
                    op(0,"hold-forward",64)
                    wins[1].act("qaMine",x=29,y=201,z=13,slot=7,maxTicks=160)
                    eventually(lambda:wins[1].act("qaBlock",x=29,y=201,z=13),lambda v:v["id"]=="minecraft:air",15)
                    op(0,"finish",64);observe("unrelated-same-chunk",0,64)
                    tp(s,wins[1],"VolumeB",18.5,201,8.4)
                    op(0,"hold-reverse",64);wins[1].act("qaMine",x=18,y=201,z=10,slot=7,maxTicks=240)
                    eventually(lambda:wins[1].act("qaBlock",x=18,y=201,z=10),lambda v:v["id"]=="minecraft:air",15)
                    op(0,"finish",reason="Inventory network topology changed")
                    s.send("setblock 18 201 10 storagedrawers:oak_trim","Changed the block");time.sleep(5)
                    observe("broken-route",0,64);op(1,"reverse",64);observe("reconnected",64,0)
                    w=wins[1];open_barrel("VolumeB",w);w.act("menuClick",index=0,inventory=2,button=0);w.act("menuClick",index=0,button=0);w.act("menuClose")
                    observe("seven-free",64,57)
                    op(0,"hold-forward",7);op(0,"abort");observe("partial-abort",64,57)
                    op(0,"outer-abort-forward",7);observe("neo-partial-rollback",64,57)
                    op(0,"forward",7);observe("partial-commit",57,64)
                    op(0,"forward",0);observe("full-target",57,64)
                    open_barrel("VolumeB",w);op(0,"hold-reverse",64)
                    w.act("menuClick",index=0,button=1);w.act("menuClick",index=0,inventory=2,button=0)
                    row["competitorBag"]=bag(w,2,32)
                    row["competitorServer"]=eventually(lambda:s.send("data get entity VolumeB Inventory","following entity data:"),lambda line:'count: 32' in line and 'minecraft:amethyst_shard' in line,10)
                    op(0,"finish",reason="Item transfer route or stock changed before commit");w.act("menuClose")
                    observe("rival-kept-half",57,32)
                else:observe("restored",57,32)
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
