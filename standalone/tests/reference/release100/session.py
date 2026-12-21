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
    sdk_engine=next(o.sdk_build.glob("unity-loader*.jar")) if o.sdk_build else engine
    if not srv.exists():
        o.author=[]
        import copy
        setup=copy.copy(o);setup.build=o.sdk_build or o.build
        copied=mixed.setup(setup,{"matrix":matrix},game)
        assert copied==matrix and [len(matrix[k]) for k in ("server",*players)]==[108,116,116]
        old_driver=srv/"plugins/multi-probe.jar"
        assert acceptance.digest(old_driver)==baseline["observer"];old_driver.unlink()
        assert {f.name:acceptance.digest(f,"sha512") for f in (srv/"plugins").glob("*.jar")}==baseline["plugins"]
        if o.config_input:
            if not o.expanded:raise ValueError("A baseline run must use the unchanged configuration")
            options={}
            for source in sorted(o.config_input.iterdir()):
                if source.is_symlink() or not source.is_file() or source.suffix!=".properties":raise ValueError(source.name)
                options[source.name]=acceptance.digest(source)
                for role in ("server",*players):
                    target=game/role/"config"/source.name
                    target.parent.mkdir(parents=True,exist_ok=True)
                    if target.exists():raise FileExistsError(target)
                    shutil.copyfile(source,target)
                    assert acceptance.digest(target)==options[source.name]
            (o.out/"config-input.json").write_text(json.dumps(options,indent=2))
        if o.expanded:
            # Additional unmodified public artifacts. Preserve every original baseline file.
            common=[next((o.expanded/loader).glob(index+"-*.jar")) for loader,index in
                    (("fabric","034"),("forge","035"),("neoforge","038"))]
            if not o.without_lithium:common.append(next((o.expanded/"neoforge").glob("006-*.jar")))
            clients=[] if o.without_renderers else [next((o.expanded/"fabric").glob(key+"-*.jar")) for key in ("002","015")]
            for role in ("server",*players):
                for f in common+([] if role=="server" else clients):
                    target=game/role/"mods"/f.name
                    if target.exists():raise RuntimeError("Duplicate archive "+target.name)
                    shutil.copyfile(f,target)
                    checksum=acceptance.digest(f,"sha512")
                    assert acceptance.digest(target,"sha512")==checksum and checksum not in copied[role].values()
                    copied[role][f.name]=checksum
        (o.out/"matrix.json").write_text(json.dumps(copied,indent=2))
    for who in players:shutil.copy2((o.sdk_build or o.build)/"unity-client-witness.jar",game/who/"unity-mods/unity-client-witness.jar")
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(o.out/("probe-"+str(time.time_ns())),[HERE/"MultiProbe.java",HERE/"NeoApiWire.java"],[sdk_engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],
        {"plugin.yml":"name: MultiProbe\nversion: '1'\nmain: qa.release100.MultiProbe\napi-version: '26.2'\ncommands: {multi71: {}}\n"},"multi-probe.jar")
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
    result={"engine":acceptance.digest(engine),"observer":acceptance.digest(plugin),"plugins":baseline["plugins"],"runs":{}}
    for phase in ("fresh","restart"):
        s=acceptance.Server(srv,phase,engine,bundle,o.cache,args)
        try:
            s.expect("Standalone ready",540)
            s.send("forceload add 0 0 32 32")
            if phase=="fresh":
                s.send("fill 0 200 0 32 200 31 stone");s.send("fill 16 201 9 27 201 11 air")
                for x,name in [(17,"storagedrawers:oak_full_drawers_2"),(22,"storagedrawers:oak_full_drawers_1"),(23,"storagedrawers:controller"),(18,"storagedrawers:oak_trim"),(19,"storagedrawers:controller"),(20,"toms_storage:inventory_connector"),(26,"minecraft:barrel"),(25,"toms_storage:inventory_connector")]:
                    s.send(f"setblock {x} 201 10 {name}","Changed the block")
                for slot in range(3,27):
                    s.send(f"minecraft:item replace block 26 201 10 container.{slot} with cobblestone 64","Replaced")
                s.send("setblock 29 201 13 dirt","Changed the block")
                time.sleep(5)
                s.send("multi71 seed","U71 seed actor=CONSOLE amount=0 physical=96,80,72",20)
            with contextlib.ExitStack() as group:
                statuses={}
                def connect(n,phase):
                    w=content.Window(o.cache/"client-home",game/n,phase+n,port,engine,n)
                    group.callback(lambda:exited(w) if w.process.poll() is None else None)
                    st=w.act("status",timeout=400)
                    assert st["remote"] and not st["visible"] and st["gpu"]
                    rendered=(o.out/(phase+n+"-client.log")).read_text("utf8",errors="replace")
                    models=re.findall(r"U72_MODELS items=(\d+) blocks=(\d+) immutable=true",rendered)
                    assert models and all(int(v)>0 for v in models[-1]),"Missing immutable post-bake snapshot"
                    statuses[n]={"remote":st["remote"],"visible":st["visible"],"gpu":st["gpu"],"modelBake":list(map(int,models[-1]))}
                    return w
                wins=[connect(n,phase) for n in players]
                row={"views":{},"login":statuses,"gpu":{n:statuses[n]["gpu"] for n in players}}
                def op(who,action,amount=0,reason=None):
                    wins[who].act("qaCommand",cmd="multi71 "+action)
                    if reason:s.expect("U71_REFUSED "+reason,15)
                    line=s.expect(f"U71 {action} actor={players[who]} amount={amount} ",16)
                    row.setdefault("operations",[]).append({"action":action,"movedOrQuoted":amount,"actor":players[who],"refusal":reason,"receipt":line})
                ids=("amethyst_shard","lapis_lazuli","gold_nugget")
                def observe(stage,physical,network):
                    describe=lambda counts:",".join(map(str,counts))
                    state=f"physical={describe(physical)} ports={describe(physical)} network={describe(network)}"
                    line=s.send("multi71 counts","U71 counts actor=CONSOLE amount=0 "+state,18)
                    views=[]
                    for name,w in zip(players,wins):
                        tp(s,w,name,26.5,201,8.4)
                        eventually(lambda:w.act("qaBlock",x=26,y=201,z=10),lambda v:v["id"]=="minecraft:barrel",16)
                        w.act("menuOpen",x=26,y=201,z=10,handSlot=7)
                        try:
                            def read():
                                slots=[v for v in w.act("menuInfo")["slots"] if v["inventory"]<0]
                                return [sum(v["count"] for v in slots if v["id"]=="minecraft:"+item) for item in ids+("cobblestone",)]
                            actual=eventually(read,lambda value:value==[*network,24*64],14)
                        finally:w.act("menuClose")
                        def read_drawers():
                            return [w.act("qaTransferState",x=x,y=201,z=10).get("nbt","") for x in (17,22)]
                        def ok(pair):
                            for index,item in enumerate(ids):
                                entries=re.findall(r'Count:(\d+),Item:\{[^}]*?id:"minecraft:'+item+'"',pair[index//2])
                                if entries!=[str(physical[index])]:return False
                            return True
                        tags=eventually(read_drawers,ok,15)
                        views.append(dict(player=name,drawerNbt=tags,physical=physical,barrel=actual[:3]))
                    row["views"][stage]=dict(server=line,clients=views)
                start=(96,80,72); empty=(0,0,0); shifted=(32,16,8); full=(64,64,64)
                if phase=="fresh":
                    for name,item in zip(players,("gold_ingot","iron_ingot")):
                        s.send("minecraft:gamemode survival "+name);s.send("minecraft:clear "+name)
                        s.send(f"minecraft:give {name} {item} 3")
                    s.send("minecraft:item replace entity VolumeB hotbar.2 with lapis_lazuli 57","Replaced")
                    observe("seed",start,empty)
                    op(0,"alias");observe("overlap-rollback",start,empty)
                    op(0,"rollback-forward",192);observe("outer-abort",start,empty)
                    op(0,"child-abort-forward",64);observe("only-parent",(32,80,72),(64,0,0))
                    op(1,"reverse",64);observe("after-parent-return",start,empty)
                    op(0,"forward",192);observe("full-forward",shifted,full)
                    op(1,"rollback-reverse",192);observe("outer-abort-reverse",shifted,full)
                    receipt=s.send("multi71 limit-forge","U71 limit-forge actor=CONSOLE amount=",20)
                    extra=int(re.search(r"amount=(\d+)",receipt)[1]);row["temporaryLapis"]=extra
                    observe("forge-seven-free",(32,16+extra,8),full)
                    op(1,"rollback-reverse",135);observe("forge-partial-rollback",(32,16+extra,8),full)
                    op(1,"reverse",135);observe("forge-partial-commit",(96,23+extra,72),(0,57,0))
                    s.send("multi71 release-fixture",f"U71 release-fixture actor=CONSOLE amount={extra} ",20)
                    observe("fixture-returned",(96,23,72),(0,57,0))
                    op(0,"forward",135);observe("refilled",shifted,full)
                    op(1,"child-abort-reverse",64);observe("only-parent-reverse",(96,16,8),(0,64,64))
                    op(1,"reverse",128);observe("returned-two",start,empty)
                    tp(s,wins[1],"VolumeB",29.5,201,11.4)
                    op(0,"hold-direct-forward",192)
                    wins[1].act("qaMine",x=29,y=201,z=13,slot=7,maxTicks=160)
                    eventually(lambda:wins[1].act("qaBlock",x=29,y=201,z=13),lambda v:v["id"]=="minecraft:air",15)
                    op(0,"finish",192);observe("unrelated-same-chunk",shifted,full)
                    tp(s,wins[1],"VolumeB",18.5,201,8.4)
                    op(1,"hold-reverse",192);wins[1].act("qaMine",x=18,y=201,z=10,slot=7,maxTicks=240)
                    eventually(lambda:wins[1].act("qaBlock",x=18,y=201,z=10),lambda v:v["id"]=="minecraft:air",15)
                    op(1,"finish",reason="Inventory network topology changed")
                    s.send("setblock 18 201 10 storagedrawers:oak_trim","Changed the block");time.sleep(5)
                    observe("broken-route",shifted,full);op(1,"reverse",192);observe("reconnected",start,empty)
                    w=wins[1]
                    def open_barrel():
                        tp(s,w,"VolumeB",26.5,201,8.4)
                        w.act("menuOpen",x=26,y=201,z=10,handSlot=7)
                    open_barrel();w.act("menuClick",index=0,inventory=2,button=0)
                    w.act("menuClick",index=1,button=0);w.act("menuClose")
                    observe("seven-free",start,(0,57,0))
                    op(0,"rollback-forward",135);observe("partial-abort",start,(0,57,0))
                    op(0,"forward",135);observe("partial-commit",(32,73,8),full)
                    op(0,"forward",0);observe("full-target",(32,73,8),full)
                    open_barrel();op(0,"hold-reverse",192)
                    w.act("menuClick",index=2,button=1);w.act("menuClick",index=0,inventory=2,button=0)
                    row["competitorBag"]=eventually(lambda:w.act("qaPlayer")["bag"],lambda bag:bag.get("2")=="minecraft:gold_nugget*32@0",15)
                    row["competitorServer"]=eventually(lambda:s.send("data get entity VolumeB Inventory","following entity data:"),lambda line:'count: 32' in line and 'minecraft:gold_nugget' in line,10)
                    op(0,"finish",reason="Item transfer route or stock changed before commit")
                    w.act("menuClose");observe("rival-kept-half",(32,73,8),(64,64,32))
                else:observe("restored",(32,73,8),(64,64,32))
                row["events"]={n:w.act("platformEvents") for n,w in zip(players,wins)}
                for counters in row["events"].values():
                    assert min(counters[k] for k in ("input","background","foreground"))>0,counters
                    assert counters["renderSubscriptions"]==1 and counters["avatars"]>0,counters
                row["bags"]={n:w.act("qaPlayer")["bag"] for n,w in zip(players,wins)}
                row["serverInventory"]={n:re.sub(r"\x1b\[[0-9;]*m","",s.send("data get entity "+n+" Inventory","following entity data:")).split("following entity data:",1)[1].strip() for n in players}
                row["machineNbt"]={str(x):s.send(f"data get block {x} 201 10","following block data:").split("following block data:",1)[1].strip() for x in (17,19,22,23,25,26)}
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

    p.add_argument("--sdk-build",type=Path)
    p.add_argument("--expanded",type=Path,help="Pinned 50-archive corpus per platform")
    p.add_argument("--config-input",type=Path,help="Optional external .properties fixtures copied into the isolated profile")
    p.add_argument("--without-lithium",action="store_true")
    p.add_argument("--without-renderers",action="store_true")
    run(p.parse_args())
