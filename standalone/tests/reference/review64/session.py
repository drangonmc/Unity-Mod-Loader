"""Compare the same Bukkit plugin under Paper and Unity using two hidden graphical clients."""
import argparse,contextlib,json,math,re,shutil,socket,sys,time,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import compile_jar,acceptance
from mining61 import mixed
from gameplay import eventually
from dual import exited
import content

NAMES=("VolumeA","VolumeB")
def change(s,cmd,marker=None):return s.send(cmd,marker)
def mode(s,kind,value):
    s.send("review64 "+kind+" "+value,"U64_MODE")
def tp(s,w,name,x,y,z,yaw=0):
    s.send(f"minecraft:tp {name} {x} {y} {z} {yaw} 0","Teleported")
    eventually(lambda:w.act("qaPlayer"),lambda r:abs(r["x"]-x)<.4 and abs(r["y"]-y)<.4 and abs(r["z"]-z)<.4,22)
def number(s,name,field):
    line=s.send(f"data get entity {name} {field}","following entity data:")
    return float(re.search(r"following entity data: (-?[\d.]+)",re.sub(r"\x1b\[[0-9;]*m","",line))[1])
def states(s,w,expected):
    v=eventually(lambda:[number(s,"VolumeA","Health"),w[0].act("qaPlayer")["health"],w[1].act("qaPlayer",name="VolumeA")["health"]],
        lambda a:all(math.isclose(n,expected,abs_tol=.002) for n in a),12)
    return v
def combat(s,w):
    a,b=w;s.send("gamerule minecraft:natural_health_regeneration false");s.send("gamerule minecraft:keep_inventory true")
    s.send("fill 0 200 0 32 200 32 stone","filled")
    for n,win,z in zip(NAMES,w,[7.5,10.0]):
        s.send("minecraft:gamemode survival "+n);s.send("minecraft:clear "+n)
        tp(s,win,n,10.5,201,z,0 if n=="VolumeA" else 180)
    s.send("minecraft:item replace entity VolumeA armor.chest with diamond_chestplate","Replaced")
    s.send("minecraft:item replace entity VolumeA hotbar.2 with shield","Replaced")
    s.send("summon minecraft:armor_stand 10.5 201 10.3 {Tags:[\"u64source\"],NoGravity:1b}","Summoned")
    rows={}
    for scenario in ["read","armor","base","cancel","shield","unblock","absorb","resist","magic","helmet","freeze"]:
        tp(s,a,"VolumeA",10.5,201,7.5)
        tp(s,b,"VolumeB",10.5,201,10.0,180)
        key=scenario if scenario not in ("shield","resist") else "read"
        mode(s,"damage",key);s.send("effect clear VolumeA");s.send("effect give VolumeA instant_health 1 5 true")
        if scenario=="absorb":s.send("effect give VolumeA absorption 30 0 true")
        if scenario=="magic":s.send('minecraft:item replace entity VolumeA armor.chest with diamond_chestplate[minecraft:enchantments={"minecraft:protection":4}]',"Replaced")
        if scenario=="helmet":s.send("minecraft:item replace entity VolumeA armor.head with iron_helmet","Replaced")
        if scenario=="resist":s.send("effect give VolumeA resistance 30 0 true")
        if scenario in ("shield","unblock"):
            a.act("qaHoldShield",slot=2)
        time.sleep(.85);states(s,w,20)
        source={"helmet":"minecraft:falling_anvil","freeze":"minecraft:freeze"}.get(scenario,"minecraft:mob_attack")
        s.send("damage VolumeA 8 "+source+" by @e[tag=u64source,limit=1]")
        line=s.expect("U64_HIT mode="+key,20)
        assert ("cancelled=true" in line)==(scenario=="cancel"),line
        vals={k:float(v) for k,v in re.findall(r"([A-Z_]+|final)=(-?[\d.Ee+-]+)",line)}
        if scenario=="shield":assert vals["BLOCKING"]<0 and vals["final"]==0,line
        if scenario=="armor":assert vals["ARMOR"]==-1,line
        if scenario=="read":assert vals["ARMOR"]<0,line
        if scenario=="absorb":assert vals["ABSORPTION"]==-1,line
        if scenario=="magic":assert vals["MAGIC"]<0,line
        if scenario=="helmet":assert vals["HARD_HAT"]<0,line
        if scenario=="freeze":assert "FREEZING" in vals,line
        if scenario=="resist":assert vals["RESISTANCE"]<0,line
        expect=20 if scenario=="cancel" else max(0,20-max(vals["final"],0))
        time.sleep(.2)
        actual=number(s,"VolumeA","Health")
        assert math.isclose(actual,expect,abs_tol=.003),(scenario,vals,actual,expect)
        rows[scenario]={"modifiers":vals,"serverAndClients":states(s,w,actual)}
        if scenario in ("shield","unblock"):a.act("qaRelease")
    # A smaller second hit in the same invulnerability window is rejected; a stronger one uses the delta.
    mode(s,"damage","read");s.send("effect clear VolumeA");s.send("effect give VolumeA instant_health 1 5 true")
    time.sleep(.8)
    for value in (4,2,12):
        s.send(f"damage VolumeA {value} minecraft:mob_attack by @e[tag=u64source,limit=1]")
    hits=[]
    for _ in range(2):
        line=s.expect("U64_HIT mode=read",12)
        hits.append({k:float(v) for k,v in re.findall(r"([A-Z_]+|final)=(-?[\d.Ee+-]+)",line)})
    assert hits[0]["INVULNERABILITY_REDUCTION"]==0 and hits[1]["INVULNERABILITY_REDUCTION"]<0,hits
    rowHealth=20-sum(h["final"] for h in hits)
    rows["cooldown"]={"hits":hits,"serverAndClients":states(s,w,rowHealth)}
    mode(s,"damage","off");s.send("effect clear VolumeA")
    return rows
def blockCount(s,x,y,z):
    line=s.send(f"data get block {x} {y} {z} Items","following block data:")
    return sum(int(n) for n in re.findall(r"count: (\d+)",re.sub(r"\x1b\[[0-9;]*m","",line)))
def view(w,x,y,z,item="minecraft:emerald"):
    data=w.act("menuOpen",x=x,y=y,z=z,handSlot=7,timeout=25)
    try:
        def total(v):return sum(row["count"] for row in v["slots"] if row["inventory"]<0 and row["id"]==item)
        # Opening and slot updates travel separately. Let the content update reach the real screen.
        time.sleep(.2)
        return total(w.act("menuInfo"))
    finally:w.act("menuClose")
def look(s,w,name,x,y,z,item="minecraft:emerald"):
    tp(s,w,name,x+.5,201,z-1.6);return view(w,x,y,z,item)
def vanillaTransfer(s,w):
    # Use a barrel as output and chest as input; two rendered clients examine both ends.
    x,y,z=9,201,13
    mode(s,"move","deny")
    s.send(f"setblock {x+1} {y} {z} barrel");s.send(f"setblock {x} {y+1} {z} chest")
    s.send(f"minecraft:item replace block {x} {y+1} {z} container.0 with emerald 8","Replaced")
    s.send(f"setblock {x} {y} {z} hopper[facing=east]");s.expect("U64_MOVE deny pull",20)
    time.sleep(.55)
    before=[blockCount(s,x,y+1,z),blockCount(s,x,y,z),blockCount(s,x+1,y,z)]
    assert before==[8,0,0],before
    assert [look(s,w[0],NAMES[0],x,y+1,z),look(s,w[1],NAMES[1],x+1,y,z)]==[8,0]
    mode(s,"move","denypush");s.expect("U64_MOVE denypush push",15);time.sleep(.5)
    assert blockCount(s,x+1,y,z)==0 and blockCount(s,x,y+1,z)+blockCount(s,x,y,z)==8
    mode(s,"move","allow")
    eventually(lambda:blockCount(s,x+1,y,z),lambda n:n==8,22)
    end=[blockCount(s,x,y+1,z),blockCount(s,x,y,z),blockCount(s,x+1,y,z)]
    assert end==[0,0,8] and look(s,w[0],NAMES[0],x+1,y,z)==8
    mode(s,"move","convert")
    s.send(f"minecraft:item replace block {x} {y+1} {z} container.0 with iron_ingot","Replaced")
    eventually(lambda:blockCount(s,x+1,y,z),lambda n:n==9,18)
    assert look(s,w[1],NAMES[1],x+1,y,z,"minecraft:diamond")==1
    assert blockCount(s,x,y+1,z)==0 and blockCount(s,x,y,z)==0
    s.send(f"minecraft:item replace block {x+1} {y} {z} container.1 with air","Replaced")
    assert blockCount(s,x+1,y,z)==8
    return {"denied":before,"allowed":end,"replacement":{"ironConsumed":1,"diamondsReceived":1}}
def machines(s,w,fresh):
    if fresh:
        mode(s,"move","deny")
        s.send("setblock 20 201 10 toms_storage:filing_cabinet")
        s.send("setblock 15 201 10 barrel");s.send("setblock 14 202 10 quietquarry:quarry_core")
        s.send("setblock 17 201 10 storagedelight:oak_drawer");s.send("setblock 14 201 10 hopper[facing=east]")
        s.send("u64machines seed","U64_MACHINES quarry=9 drawer=4");time.sleep(.6)
        s.send("u64machines counts","U64_MACHINES quarry=9 drawer=4")
        first=[look(s,w[0],NAMES[0],14,202,10),look(s,w[1],NAMES[1],15,201,10)]
        assert first==[9,0],first
        s.send("u64machines move","U64_MACHINES quarry=7 drawer=6");time.sleep(.55)
        assert blockCount(s,14,201,10)==blockCount(s,15,201,10)==0
        for operation,direction,expected in [("forward","forge-to-neo",[0,1]),("reverse","neo-to-forge",[1,0])]:
            s.send("u64machines "+operation,"U64_DIRECTION "+direction+" damage=17 rollback=true commit=true",20)
            counts=[look(s,w[0],NAMES[0],17,201,10,"minecraft:diamond_pickaxe"),look(s,w[1],NAMES[1],20,201,10,"minecraft:diamond_pickaxe")]
            assert counts==expected,(operation,counts,expected)
    else:
        assert look(s,w[0],NAMES[0],17,201,10,"minecraft:diamond_pickaxe")==1
        assert look(s,w[1],NAMES[1],20,201,10,"minecraft:diamond_pickaxe")==0
    if fresh:
        mode(s,"move","one")
        s.expect("U64_MOVE one pull",20)
        eventually(lambda:blockCount(s,14,201,10),lambda n:n==1,12)
        mode(s,"move","denypull")
        eventually(lambda:blockCount(s,15,201,10),lambda n:n==1,12)
        mode(s,"move","deny")
    s.send("u64machines counts","U64_MACHINES quarry=6 drawer=6")
    assert blockCount(s,15,201,10)==1 and blockCount(s,14,201,10)==0
    rows=[look(s,w[0],NAMES[0],14,202,10),look(s,w[1],NAMES[1],17,201,10)]
    assert rows==[6,6],rows
    return rows
def run(o):
    o.out.mkdir(parents=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    api=[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs]
    plugin=compile_jar(o.out/"compile-plugin",[HERE/"Behavior.java"],api,{"plugin.yml":"name: Behavior64\nversion: '1'\nmain: qa.review64.Behavior\napi-version: '26.2'\ncommands: {review64: {}}\n"},"behavior.jar")
    engine=next(o.build.glob("unity-loader*.jar"))
    result={"engine":acceptance.digest(engine),"plugin":acceptance.digest(plugin),"role":o.role,"runs":{}}
    game=o.out/"instance";srv=game/"server"
    if o.role=="unity":
        o.author=[];old=json.loads((o.base/"result.json").read_bytes())
        result["matrix"]=mixed.setup(o,old,game);result["originalPlugins"]=old["plugins"]
        assert len(result["matrix"]["server"])==107 and len(old["plugins"])==18
        fixture=compile_jar(o.out/"compile-machines",[HERE/"Machines.java"],[engine,*libs],{"META-INF/mods.toml":'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="transferwitness"\nversion="1"\n'},"machines.jar")
        # Both clients use the same fixture for the Forge handshake.
        for role in (*NAMES,"server"):shutil.copy2(fixture,game/role/"mods"/fixture.name)
        result["fixture"]=acceptance.digest(fixture)
    else:
        (srv/"plugins").mkdir(parents=True)
        for n in NAMES:
            q=game/n/"unity-mods";q.mkdir(parents=True);shutil.copy2(o.build/"unity-client-witness.jar",q)
            shutil.copy2(o.base/"instance"/n/"options.txt",q.parent/"options.txt")
    shutil.copy2(plugin,srv/"plugins"/plugin.name);shutil.copy2(o.eula,srv/"eula.txt")
    with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
    (srv/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\nlevel-type=minecraft:flat\nview-distance=3\nsimulation-distance=3\ngenerate-structures=false\n")
    bundle=o.cache/"mojang-server-26.2.jar";args=["java","-XX:ActiveProcessorCount=4","-Xmx2700m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8"]
    if o.role=="paper":
        with zipfile.ZipFile(o.paper) as z:sha,_,file=z.read("META-INF/download-context").decode().strip().split()
        assert acceptance.digest(bundle)==sha;(srv/"cache").mkdir();shutil.copy2(bundle,srv/"cache"/file)
        args+=["-jar",str(o.paper),"nogui"]
    else:args+=["-Dmc.unity.pluginsDir="+str(srv/"plugins"),"-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    for phase in ["fresh","restart"]:
        s=acceptance.Server(srv,phase,engine,bundle,o.cache,args)
        try:
            s.expect("Done \\(" if o.role=="paper" else "Standalone ready",300)
            s.send("forceload add 0 0 32 32")
            with contextlib.ExitStack() as group:
                ws=[]
                for name in NAMES:
                    w=content.Window(o.cache/"client-home",game/name,phase+name,port,engine,name)
                    group.callback(exited,w)
                    state=w.act("status",timeout=220)
                    assert state["remote"] and not state["visible"] and state["gpu"];ws.append(w)
                row={}
                if phase=="fresh":
                    row["damage"]=combat(s,ws)
                    row["transfer"]=vanillaTransfer(s,ws)
                    mode(s,"move","deny")
                    if o.role=="unity":row["machineViews"]=machines(s,ws,True)
                    # Player B views A after the same login view survives a death and respawn.
                    s.send("damage VolumeA 1000 minecraft:generic_kill")
                    eventually(lambda:ws[0].act("qaPlayer"),lambda p:p["dead"],15)
                    ws[0].act("qaRespawn")
                    eventually(lambda:ws[0].act("qaPlayer"),lambda p:not p["dead"],20)
                    s.send("review64 handle","U64_HANDLE_OK",15)
                    for i,n in enumerate(NAMES):tp(s,ws[i],n,10.5+i,201,10.5)
                else:
                    assert look(s,ws[0],NAMES[0],10,201,13)==8 and blockCount(s,10,201,13)==8
                    assert blockCount(s,9,202,13)==blockCount(s,9,201,13)==0
                if o.role=="unity" and phase=="restart":row["machineViews"]=machines(s,ws,False)
                row["gpu"]={n:w.act("status")["gpu"] for n,w in zip(NAMES,ws)}
                row["bags"]={n:w.act("qaPlayer")["bag"] for n,w in zip(NAMES,ws)}
                row["serverInventory"]={n:re.sub(r"\x1b\[[0-9;]*m","",s.send("data get entity "+n+" Inventory","following entity data:")).split("following entity data:",1)[1].strip() for n in NAMES}
                if phase=="restart":assert row["serverInventory"]==result["runs"]["fresh"]["serverInventory"]
                if phase=="restart":assert row["bags"]==result["runs"]["fresh"]["bags"]
                result["runs"][phase]=row
            s.send("save-all flush","Saved the game",120)
        finally:s.close()
        (o.out/(phase+".json")).write_text(json.dumps(result["runs"][phase],indent=2),"utf8")
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("build","out","cache","base","eula","paper"):p.add_argument("--"+name,type=lambda s:Path(s).resolve(),required=True)
    p.add_argument("--role",choices=["paper","unity"],required=True)
    run(p.parse_args())
