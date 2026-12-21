"""Run the existing two-client gameplay checks after adding one author-distributed Forge JAR."""
import argparse
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parents[1]),str(HERE.parent)]
import acceptance
from review62fix.matrix import MatrixServer
from contracts62 import mixed

def carry(server,windows):
    from gameplay import teleport,eventually
    from content import observed
    actor=windows[0];name=mixed.base.PLAYERS[0]
    # Both hands empty, a filled barrel and its destination above a solid floor.
    server.send(f"item replace entity {name} hotbar.6 with air")
    server.send(f"item replace entity {name} weapon.offhand with air")
    server.send("setblock 11 220 12 barrel[facing=north]")
    server.send("item replace block 11 220 12 container.0 with emerald 7","Replaced")
    teleport(server,actor,name,11.5,220,11.0)
    mixed.base.inspect_both(windows,11,12,"minecraft:barrel")
    actor.act("qaKey63",name="key.carry.desc",down=True)
    try:
        import time
        time.sleep(.35)
        actor.act("qaRight",slot=6,x=11,y=220,z=12)
        observed(server,"block 11 220 12 air","CARRY63_LIFTED",12)
        mixed.base.inspect_both(windows,11,12,"minecraft:air")
        teleport(server,actor,name,13.5,220,11.0)
        actor.act("qaRight",slot=6,x=13,y=219,z=12,top=True)
        observed(server,"block 13 220 12 barrel","CARRY63_PLACED",12)
        mixed.base.inspect_both(windows,13,12,"minecraft:barrel")
        server.send("data get block 13 220 12 Items",r"7.*minecraft:emerald|minecraft:emerald.*7")
        return {"from":[11,220,12],"to":[13,220,12],"contents":"7 emeralds"}
    finally:
        actor.act("qaKey63",name="key.carry.desc",down=False)

def play(server,windows):
    row=mixed.play(server,windows)
    row["carryOn"]=carry(server,windows)
    row["bags"]=mixed.base.inventory(server,windows)
    row["players"]={n:mixed.harvest.player(server,w,n) for n,w in zip(mixed.base.PLAYERS,windows)}
    return row

def restore(server,windows,fresh):
    row=mixed.restore(server,windows,fresh)
    row["carriedBarrel"]=mixed.base.inspect_both(windows,13,12,"minecraft:barrel")
    server.send("data get block 13 220 12 Items",r"7.*minecraft:emerald|minecraft:emerald.*7")
    return row

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for arg in ("out","base","cache","build","eula","author"):
        parser.add_argument("--"+arg,required=True,type=lambda path:Path(path).resolve())
    parser.add_argument("--carry-only",action="store_true")
    opt=parser.parse_args()
    opt.author=[opt.author]
    acceptance.Server=MatrixServer
    if opt.carry_only:
        def standalone(server,windows):
            server.send("fill 6 219 6 18 219 18 bedrock")
            return {"carryOn":carry(server,windows)}
        def saved(server,windows,fresh):
            res=mixed.base.inspect_both(windows,13,12,"minecraft:barrel")
            server.send("data get block 13 220 12 Items",r"7.*minecraft:emerald|minecraft:emerald.*7")
            return {"carriedBarrel":res}
        mixed.base.run(opt,standalone,saved,106)
    else:mixed.base.run(opt,play,restore,106)
