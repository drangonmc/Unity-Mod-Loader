"""Two rendered clients, normal mining packets, authoritative loot and save reload."""
import argparse
import contextlib
import json
import shutil
import socket
import time
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parent), str(HERE.parents[1])]
import acceptance, beta25, content, gameplay
from dual import exited

PLAYERS = ("VolumeA", "VolumeB")
WINDOW = "hammers:iron_hammer"

def inventory(server,clients):
    bags=beta25.bags(server,clients)
    for who,bag in bags.items():
        for slot,item in bag.items():
            amount=int(item.rsplit("@",1)[1])
            if amount:
                match='data entity %s Inventory[{Slot:%sb,components:{"minecraft:damage":%s}}]' % (who,slot,amount)
                content.observed(server,match,"TOOL_"+who+"_"+slot)
    return bags

def setup(o,old,root):
    matrix={}
    for role,files in old["matrix"].items():
        src=o.base/"instance"/role
        dest=root/role
        mods=dest/"mods"
        mods.mkdir(parents=True)
        for name,digest in files.items():
            if acceptance.digest(src/"mods"/name,"sha512")!=digest:raise ValueError(name)
            shutil.copy2(src/"mods"/name,mods/name)
        matrix[role]=dict(files)
        for original in o.author:
            if original.name in files:raise ValueError(original.name)
            shutil.copy2(original,mods/original.name)
            matrix[role][original.name]=acceptance.digest(original,"sha512")
        if role!="server":
            qa=dest/"unity-mods";qa.mkdir()
            shutil.copy2(o.build/"unity-client-witness.jar",qa)
            shutil.copy2(src/"options.txt",dest/"options.txt")
        else:
            shutil.copytree(src/"plugins",dest/"plugins",ignore=shutil.ignore_patterns("*.log","*.lck","*.lock"))
            if (src/"libraries").exists():shutil.copytree(src/"libraries",dest/"libraries")
            shutil.copy2(o.eula,dest/"eula.txt")
            voice=dest/"config/voicechat/voicechat-server.properties"
            voice.parent.mkdir(parents=True);voice.write_text("port=-1\nbind_address=127.0.0.1\n","utf8")
    return matrix

def inspect_both(windows,x,z,expected,y=220):
    states={}
    for name,window in zip(PLAYERS,windows):
        value=gameplay.eventually(lambda:window.act("qaBlock",x=x,y=y,z=z),lambda v:v["id"]==expected,25)
        states[name]=value["state"]
    return states

def play(server,ws):
    a,b=ws
    for name in PLAYERS:
        server.send("gamemode survival "+name)
        server.send("clear "+name)
    server.send("gamerule minecraft:spawn_mobs false")
    server.send("fill 2 219 2 34 219 15 bedrock")
    server.send("fill 2 220 2 34 224 15 air")
    server.send("fill 7 220 10 9 222 10 stone")
    server.send("item replace entity VolumeA hotbar.0 with "+WINDOW,"Replaced")
    server.send("item replace entity VolumeB hotbar.0 with simplehammers:iron_hammer","Replaced")
    gameplay.teleport(server,a,"VolumeA",8.5,220,6.8)
    gameplay.teleport(server,b,"VolumeB",12.5,220,7.5)
    inspect_both(ws,8,10,"minecraft:stone",221)
    def speed():
        return a.act("qaMining61",slot=0,x=8,y=221,z=10)
    flat=gameplay.eventually(speed,lambda v:v["progress"]>0 and v["tool"]==WINDOW and v["ground"] and v["w"]=="minecraft:stone")
    print("Flat surface",flat,flush=True)
    server.send("setblock 7 221 10 deepslate","Changed the block")
    inspect_both(ws,7,10,"minecraft:deepslate",221)
    deepslate=speed()
    print("Mixed-pack deepslate",deepslate,flush=True)
    server.send("setblock 7 221 10 iron_block","Changed the block")
    inspect_both(ws,7,10,"minecraft:iron_block",221)
    harder=gameplay.eventually(speed,lambda v:0<v["progress"]<flat["progress"],15)
    mined=a.act("qaMine",slot=0,x=8,y=221,z=10,maxTicks=220)
    for x in range(7,10):
        for y in range(220,223):
            content.observed(server,f"block {x} {y} 10 minecraft:air",f"HAMMER_{x}_{y}")
            inspect_both(ws,x,10,"minecraft:air",y)
    gameplay.teleport(server,a,"VolumeA",8.5,220,10.5)
    def count(bag,id):
        return sum(int(v.split("*")[1].split("@")[0]) for v in bag.values() if v.startswith(id+"*"))
    for x in (7.5,9.5,8.5):
        gameplay.teleport(server,a,"VolumeA",x,220,10.5)
        time.sleep(.7)
    drops=gameplay.eventually(lambda:a.act("qaPlayer")["bag"],lambda bag:count(bag,"minecraft:cobblestone")==8 and count(bag,"minecraft:iron_block")==1,18)
    gameplay.teleport(server,b,"VolumeB",20.5,220,6.8)
    server.send("setblock 20 220 10 diamond_ore","Changed the block")
    inspect_both(ws,20,10,"minecraft:diamond_ore")
    server.send("item replace entity VolumeB hotbar.1 with wooden_pickaxe","Replaced")
    wrong=b.act("qaMining61",slot=1,x=20,y=220,z=10)
    assert not wrong["correctTool"],wrong
    b.act("qaMine",slot=1,x=20,y=220,z=10,maxTicks=420)
    content.observed(server,"block 20 220 10 minecraft:air","WOOD_BROKE_ORE",20)
    inspect_both(ws,20,10,"minecraft:air")
    server.send('execute unless entity @e[type=item,nbt={Item:{id:"minecraft:diamond"}}] run say NO_WOODEN_DIAMOND',r"\[Server\] NO_WOODEN_DIAMOND")
    assert count(b.act("qaPlayer")["bag"],"minecraft:diamond")==0
    server.send("setblock 20 220 10 diamond_ore","Changed the block")
    inspect_both(ws,20,10,"minecraft:diamond_ore")
    correct=b.act("qaMining61",slot=0,x=20,y=220,z=10)
    assert correct["correctTool"] and correct["progress"]>wrong["progress"],(wrong,correct)
    b.act("qaMine",slot=0,x=20,y=220,z=10,maxTicks=220)
    content.observed(server,"block 20 220 10 minecraft:air","IRON_BROKE_ORE",20)
    gameplay.teleport(server,b,"VolumeB",20.5,220,10.5)
    gameplay.eventually(lambda:b.act("qaPlayer")["bag"],lambda v:count(v,"minecraft:diamond")==1,20)
    bags=inventory(server,ws)
    for name in PLAYERS:
        assert int(bags[name]["0"].split("@")[1])>0,bags
    assert bags["VolumeB"]["1"]=="minecraft:wooden_pickaxe*1@1",bags
    return dict(flat=flat,deepslate=deepslate,harder=harder,mined=mined,loot=drops,wrong=wrong,correct=correct,bags=bags)

def run(o,scenario=play,restore_scenario=None,baseline_count=102):
    o.out.mkdir()
    old=json.loads((o.base/"result.json").read_bytes());assert len(old["plugins"])==18 and len(old["matrix"]["server"])==baseline_count
    root=o.out/"instance";matrix=setup(o,old,root)
    serverDir=root/"server"
    with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
    (serverDir/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\nlevel-type=minecraft:flat\ndifficulty=peaceful\nview-distance=3\nsimulation-distance=3\ngenerate-structures=false\n")
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    engine=next(o.build.glob("unity-loader*.jar"));bundle=o.cache/"mojang-server-26.2.jar"
    result=dict(engine=acceptance.digest(engine),matrix=matrix,plugins=old["plugins"],runs={})
    for phase in ("fresh","restart"):
        s=acceptance.Server(serverDir,phase,engine,bundle,o.cache,["java","-XX:ActiveProcessorCount=4","-Xmx2900m","-Dmc.unity.contentQA=true","-Dstdout.encoding=UTF-8","-Dmc.unity.pluginsDir="+str(serverDir/"plugins"),"-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"])
        try:
            s.expect("Standalone ready",320)
            s.send("forceload add 0 0 32 16")
            with contextlib.ExitStack() as group:
                windows=[];gpu={}
                for n in PLAYERS:
                    w=content.Window(o.cache/"client-home",root/n,phase+n,port,engine,n);group.callback(exited,w)
                    st=w.act("status",timeout=200);assert st["remote"] and st["gpu"] and not st["visible"];windows.append(w);gpu[n]=st["gpu"]
                if phase=="fresh":observations=scenario(s,windows)
                elif restore_scenario is not None:observations=restore_scenario(s,windows,result["runs"]["fresh"])
                else:
                    bags=inventory(s,windows);assert bags==result["runs"]["fresh"]["bags"]
                    for x in range(7,10):
                        for y in range(220,223):
                            content.observed(s,f"block {x} {y} 10 minecraft:air",f"SAVED_{x}_{y}")
                    observations=dict(bags=bags,hammerSite=inspect_both(windows,8,10,"minecraft:air",221),oreSite=inspect_both(windows,20,10,"minecraft:air"))
                result["runs"][phase]={**observations,"gpu":gpu}
            s.send("save-all flush","Saved the game",130)
        finally:s.close()
        (o.out/(phase+".json")).write_text(json.dumps(result["runs"][phase],indent=2),"utf8")
    for role,files in matrix.items():
        assert {p.name:acceptance.digest(p,"sha512") for p in (root/role/"mods").glob("*.jar")}==files
    assert {p.name:acceptance.digest(p,"sha512") for p in (serverDir/"plugins").glob("*.jar")}==old["plugins"]
    result["logs"]={p.name:acceptance.digest(p) for p in o.out.glob("*.log")}
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("out","build","cache","base","eula"):p.add_argument("--"+key,type=lambda s:Path(s).resolve(),required=True)
    p.add_argument("--author",action="append",type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
