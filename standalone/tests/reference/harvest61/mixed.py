"""Ore loot, XP and durability observed independently on the server and two hidden clients."""
import argparse,json,re,shutil,sys,time
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
from mining61 import mixed as base
from content import observed
from gameplay import eventually,teleport
NAMES=base.PLAYERS
ORES=("nether_ores_reborn:diamond_ore","orevariants:andesite_diamond_ore")
X=(8,28)

def total_at(level,points):
    if level<17:return level*level+6*level+points
    if level<32:return (5*level*level-81*level+720)//2+points
    return (9*level*level-325*level+4440)//2+points

def player(server,window,name):
    def sample():
        raw=server.send("data get entity "+name+" XpTotal","following entity data:")
        total=int(re.search(r"following entity data: (-?\d+)",raw)[1])
        return total,window.act("qaPlayer")
    total,state=eventually(sample,lambda pair:total_at(pair[1]["xpLevel"],pair[1]["xpPoints"])==pair[0],12)
    return dict(xp=total,level=state["xpLevel"],points=state["xpPoints"],bag=state["bag"])

def amount(bag,id):
    return sum(int(v.split("*")[1].split("@")[0]) for v in bag.values() if v.startswith(id+"*"))

def capture(w,name):
    label=name.lower()
    w.act("qaShot44",label=label)
    file=w.game.parent.parent/(name+".png")
    shutil.copy2(w.game/"unity-qa"/(label+".png"),file)
    return base.acceptance.digest(file)

def mine(s,windows,index,kind,seq):
    w=windows[index];name=NAMES[index];x=X[index];ore=ORES[index];pos=dict(x=x,y=220,z=10)
    slot={"wrong":0,"silk":1,"fortune":2}[kind]
    teleport(s,w,name,x+.5,220,7.65)
    s.send(f"setblock {x} 220 10 {ore}","Changed the block")
    base.inspect_both(windows,x,10,ore)
    before=player(s,w,name)
    snapshot=eventually(lambda:w.act("qaMining61",slot=slot,**pos),lambda v:v["tool"]==("minecraft:wooden_pickaxe" if kind=="wrong" else "minecraft:diamond_pickaxe") and v["ground"])
    assert snapshot["correctTool"]==(kind!="wrong"),snapshot
    picture=capture(w,"fresh-"+name+"-ore") if kind=="fortune" and seq==2 else None
    w.act("qaMine",slot=slot,maxTicks=550,timeout=55,**pos)
    observed(s,f"block {x} 220 10 air",f"HARVEST_{index}_{seq}_AIR",25)
    base.inspect_both(windows,x,10,"minecraft:air")
    teleport(s,w,name,x+.5,220,10.5)
    time.sleep(.9)
    for entity in ("item","experience_orb"):
        condition=f"@e[type=minecraft:{entity},x={x},y=220,z=10,distance=..5]"
        deadline=time.monotonic()+18
        while True:
            s.send(f"execute if entity {condition} run say PICKUP_WAIT")
            line=s.send(f"execute unless entity {condition} run say PICKUP_DONE",r"\[Server\] PICKUP_(?:DONE|WAIT)")
            if "PICKUP_DONE" in line:break
            if time.monotonic()>deadline:raise AssertionError((entity,name))
            time.sleep(.15)
    after=player(s,w,name)
    expected="minecraft:diamond" if kind!="silk" else ore
    gems=amount(after["bag"],expected)-amount(before["bag"],expected)
    xp=after["xp"]-before["xp"]
    wear=int(after["bag"][str(slot)].split("@")[1])-int(before["bag"][str(slot)].split("@")[1])
    if kind=="fortune":assert 1<=gems<=4 and xp>0,(kind,gems,xp,after)
    elif kind=="silk":assert gems==1 and xp==0,(kind,gems,xp,after)
    else:assert gems==0 and xp==0,(kind,gems,xp,after)
    assert wear==1,(kind,wear)
    return dict(kind=kind,item=expected,count=gems,experience=xp,wear=wear,bothAir=True,tool=snapshot["tool"],screenshot=picture)

def play(s,windows):
    s.send("fill 2 219 2 36 219 16 bedrock");s.send("fill 2 220 2 36 224 16 air")
    for i,(name,w) in enumerate(zip(NAMES,windows)):
        s.send("gamemode survival "+name);s.send("clear "+name)
        teleport(s,w,name,X[i]+.5,220,7.65)
        for slot,item in enumerate(["wooden_pickaxe","diamond_pickaxe[minecraft:enchantments={\"minecraft:silk_touch\":1}]","diamond_pickaxe[minecraft:enchantments={\"minecraft:fortune\":3}]"]):
            s.send(f"item replace entity {name} hotbar.{slot} with {item}","Replaced")
    s.send("setblock 17 220 10 rangedwirelessredstone:redstone_receiver[facing=north]","Changed the block")
    base.inspect_both(windows,17,10,"rangedwirelessredstone:redstone_receiver")
    surface={n:w.act("qaSurface61",x=17,y=220,z=10) for n,w in zip(NAMES,windows)}
    for data in surface.values():
        assert data["forgeAppearance"] and data["neoAppearance"] and "facing=east" in data["rotated"],data
        assert data["forgeCreator"]==data["neoCreator"]=="rangedwirelessredstone" and data["worldLight"]==data["light"],data
    out={}
    for i,name in enumerate(NAMES):
        trials=[mine(s,windows,i,k,j) for j,k in enumerate(["wrong","silk"])]
        for j in range(12):
            trials.append(mine(s,windows,i,"fortune",j+2))
            fortunes=[r for r in trials if r["kind"]=="fortune"]
            if len(fortunes)>=4 and any(r["count"]>1 for r in fortunes):break
        assert any(r["count"]>1 for r in fortunes)
        out[name]=dict(ore=ORES[i],trials=trials)
    return dict(ores=out,surface=surface,bags=base.inventory(s,windows),players={n:player(s,w,n) for n,w in zip(NAMES,windows)})

def restore(s,windows,fresh):
    bags=base.inventory(s,windows);assert bags==fresh["bags"]
    data={n:player(s,w,n)for n,w in zip(NAMES,windows)}
    assert data==fresh["players"]
    states={}
    for x in X:
        observed(s,f"block {x} 220 10 air",f"HARVEST_SAVED_{x}")
        observed(s,f"block {x} 219 10 bedrock",f"HARVEST_BASE_{x}")
        states[str(x)]=base.inspect_both(windows,x,10,"minecraft:air")
    return dict(bags=bags,players=data,world=states,screenshots={n:capture(w,"restart-"+n+"-world") for n,w in zip(NAMES,windows)})

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("out","build","cache","base","eula"):p.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--author",action="append",type=lambda v:Path(v).resolve(),required=True)
    base.run(p.parse_args(),play,restore,103)
