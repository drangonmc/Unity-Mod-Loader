"""Drive the original mods from real clients and check their independent server state."""
import re
from content import observed
from gameplay import eventually,teleport

WINDOW="mcwwindows:oak_four_window"
TRANSMITTER="rangedwirelessredstone:redstone_transmitter"
EMITTER="gircredstone:emitter"
ACCEPTOR="gircredstone:acceptor"

def verify(s,windows,fresh):
    a,b=windows
    def check(block,where,marker):
        observed(s,f"block {where} {block}",marker,18)
    def read(client,x,z):
        return client.act("qaBlock",x=x,y=206,z=z)
    def both(x,z,id,expected=None):
        result={}
        for who,window in zip(("VolumeA","VolumeB"),windows):
            data=eventually(lambda:read(window,x,z),lambda q:q["id"]==id and (expected is None or expected in q["state"]),18)
            result[who]=data["state"]
        return result
    def nbt(where):
        return s.send("data get block "+where,"following block data:|following block entity data:|following data:",16)
    if fresh:
        s.send("forceload add 32 32 47 57")
        s.send("fill 32 205 32 47 205 54 stone")
        s.send("fill 32 206 32 47 210 54 air")
        s.send("setblock 35 206 38 piston[facing=east]")
        s.send("setblock 36 206 38 "+WINDOW)
        s.send("setblock 35 206 39 lever[face=floor]")
        s.send("setblock 40 206 38 furnace")
        s.send("setblock 43 206 41 repeater[facing=north]")
        s.send("setblock 44 206 42 "+TRANSMITTER)
        s.send("setblock 43 206 42 air")
        s.send("setblock 43 206 47 "+ACCEPTOR)
        s.send("setblock 45 206 47 "+EMITTER)
        teleport(s,a,"VolumeA",35.5,206,41.4)
        teleport(s,b,"VolumeB",43.5,206,49.7)
        both(36,38,WINDOW)
        a.act("qaRight",x=35,y=206,z=39,slot=0)
        check("minecraft:piston_head[facing=east]","36 206 38","EXT_PISTON_HEAD")
        check("minecraft:air","37 206 38","EXT_WINDOW_DESTROYED")
        s.send("item replace block 40 206 38 container.0 with raw_iron","Replaced")
        s.send("item replace block 40 206 38 container.1 with "+WINDOW,"Replaced")
        check("minecraft:furnace[lit=true]","40 206 38","EXT_FURNACE_LIT")
        fuel=nbt("40 206 38")
        if not re.search(r"lit_total_time:\s*300[sS]?\b",fuel):raise AssertionError(fuel)
        both(40,38,"minecraft:furnace","lit=true")
        teleport(s,a,"VolumeA",43.5,206,44.6)
        s.send("item replace entity VolumeA hotbar.1 with minecraft:redstone","Replaced")
        a.act("qaRight",x=43,y=205,z=42,slot=1,top=True)
        s.send("item replace entity VolumeB hotbar.2 with gircredstone:linker","Replaced")
        b.act("qaRight",x=43,y=206,z=47,slot=2,top=True)
        selected=s.send("data get entity VolumeB SelectedItem","following entity data:",15)
        if "linkingToolTag" not in selected:raise AssertionError(selected)
        teleport(s,b,"VolumeB",45.5,206,49.7)
        b.act("qaRight",x=45,y=206,z=47,slot=2,top=True)
    else:
        fuel=None;selected=None
        teleport(s,a,"VolumeA",35.5,206,41.4)
        teleport(s,b,"VolumeB",45.5,206,49.7)
    check("minecraft:piston_head[facing=east]","36 206 38","EXT_HEAD_SAVED")
    check("minecraft:air","37 206 38","EXT_DESTINATION_EMPTY")
    check("minecraft:redstone_wire[east=side,north=side,west=none,south=none]","43 206 42","EXT_WIRE_CONNECTED")
    observed(s,'data block 40 206 38 Items[{Slot:2b,id:"minecraft:iron_ingot",count:1}]',"EXT_SMELTED",35)
    observed(s,'data block 45 206 47 {xLinkedPos:43,yLinkedPos:206,zLinkedPos:47}',"EXT_LINKED",15)
    return {"fuelWhenLit":fuel,"selectedAfterFirstUse":selected,"pistonHead":both(36,38,"minecraft:piston_head"),
            "pistonDestination":both(37,38,"minecraft:air"),"wire":both(43,42,"minecraft:redstone_wire","east=side"),
            "transmitter":both(44,42,TRANSMITTER),"emitter":both(45,47,EMITTER),
            "serverFurnace":nbt("40 206 38"),"serverEmitter":nbt("45 206 47")}

