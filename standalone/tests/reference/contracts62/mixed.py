"""Regression on the original 105-mod, 18-plugin pack with one ordinary Fabric test mod."""
import argparse,json,sys,time
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
from harvest61 import mixed as harvest
from mining61 import mixed as base
from content import observed
from gameplay import teleport,eventually

def play(server,clients):
    row=harvest.play(server,clients)
    added={}
    for index,(name,client) in enumerate(zip(base.PLAYERS,clients)):
        x=harvest.X[index];pos=dict(x=x,y=220,z=10)
        teleport(server,client,name,x+.5,220,7.5)
        before=harvest.player(server,client,name)
        ore="surfacefabric:"+("conditional" if index==0 else "direct")
        server.send(f"setblock {x} 220 10 {ore}","Changed the block")
        base.inspect_both(clients,x,10,ore)
        client.act("qaMine",slot=2,maxTicks=220,**pos)
        observed(server,f"block {x} 220 10 air","FABRIC62_MINED_"+name,18)
        base.inspect_both(clients,x,10,"minecraft:air");teleport(server,client,name,x+.5,220,10.5)
        after=eventually(lambda:harvest.player(server,client,name),lambda p:p["xp"]==before["xp"]+5,15)
        server.send(f'item replace entity {name} hotbar.8 with surfacefabric:token[minecraft:custom_name="remainder"]',"Replaced")
        server.send(f"setblock {x+1} 220 10 crafting_table","Changed the block")
        base.inspect_both(clients,x+1,10,"minecraft:crafting_table")
        client.act("menuOpen",handSlot=7,x=x+1,y=220,z=10)
        crafted=client.act("qaCraft62",timeout=25)
        client.act("menuClose")
        bag=eventually(lambda:client.act("qaPlayer")["bag"],lambda v:harvest.amount(v,"minecraft:emerald")==1 and
            harvest.amount(v,"minecraft:diamond")==harvest.amount(after["bag"],"minecraft:diamond")+1)
        added[name]=dict(block=ore,xpBefore=before["xp"],xpAfter=after["xp"],workbench=crafted,remainderStored=True)
    row.update(extra=added,bags=base.inventory(server,clients),players={n:harvest.player(server,w,n) for n,w in zip(base.PLAYERS,clients)})
    return row

def restore(s,windows,fresh):
    row=harvest.restore(s,windows,fresh)
    for x in harvest.X:
        observed(s,f"block {x+1} 220 10 crafting_table",f"WORKBENCH62_{x}")
        base.inspect_both(windows,x+1,10,"minecraft:crafting_table")
    return row
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("out","build","base","cache","eula","author"):p.add_argument("--"+key,required=True,type=lambda s:Path(s).resolve())
    o=p.parse_args();o.author=[o.author];base.run(o,play,restore,105)
