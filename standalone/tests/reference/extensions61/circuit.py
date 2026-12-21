"""Reopen the persisted mixed world and drive a saved wireless link in both directions."""
import argparse,contextlib,json,shutil,socket,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
import acceptance,content,beta25
from dual import exited
from gameplay import eventually,teleport

def run(o):
    o.out.mkdir()
    base=json.loads((o.mixed/"result.json").read_bytes())
    assert acceptance.digest(o.engine)==base["engine"] and len(base["matrix"]["server"])==102
    acceptor=(43,206,47);names=("VolumeA","VolumeB")
    root=o.mixed/"instance";game=root/"server";bundle=o.cache/"mojang-server-26.2.jar"
    props=(game/"server.properties").read_text("utf8")
    port=int(next(l.split("=",1)[1] for l in props.splitlines() if l.startswith("server-port=")))
    # Ensure the voice server has the same independent loopback port as this Minecraft instance.
    voice=game/"config/voicechat/voicechat-server.properties"
    if voice.is_file():
        import re
        settings=voice.read_text("utf8")
        settings=re.sub(r"(?m)^port=.*$","port=-1",settings)
        voice.write_text(settings,"utf8")
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    server=acceptance.Server(game,"post-restart",o.engine,bundle,o.cache,["java","-XX:ActiveProcessorCount=4","-Xmx2600m","-Dmc.unity.contentQA=true","-Dmc.unity.pluginsDir="+str(game/"plugins"),"-Dstdout.encoding=UTF-8","-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"])
    rows=[]
    try:
        server.expect("Standalone ready",300)
        with contextlib.ExitStack() as stack:
            clients=[]
            for name in names:
                win=content.Window(o.cache/"client-home",root/name,"post"+name,port,o.engine,name)
                stack.callback(exited,win);clients.append(win)
                status=win.act("status",timeout=200)
                assert status["remote"] and status["gpu"] and not status["visible"]
            for idx,who in enumerate(names):teleport(server,clients[idx],who,44.5+idx,206,50.45)
            server.send("setblock 45 206 48 minecraft:air")
            server.send("setblock 45 206 48 minecraft:lever[face=floor]","Changed the block")
            for index,on in enumerate((True,False)):
                client=clients[1-index]
                expected="powered="+str(not on).lower()
                for window in clients:
                    eventually(lambda:window.act("qaBlock",x=45,y=206,z=48),
                               lambda row:row["id"]=="minecraft:lever" and expected in row["state"],20)
                client.act("qaRight",x=45,y=206,z=48,slot=0)
                content.observed(server,"block 45 206 48 minecraft:lever[powered="+str(on).lower()+"]","EXT_LEVER_"+str(index),12)
                state="power="+str(on).lower()
                content.observed(server,"block 43 206 47 gircredstone:acceptor["+state+"]","EXT_REMOTE_"+str(index),12)
                seen={}
                for who,window in zip(names,clients):
                    seen[who]=eventually(lambda:window.act("qaBlock",x=acceptor[0],y=acceptor[1],z=acceptor[2]),lambda row:state in row["state"],12)["state"]
                rows.append(dict(controlledBy=names[1-index],powered=on,clients=seen))
            bags=beta25.bags(server,clients)
            assert bags==base["runs"][1]["restoredBags"]
        server.send("save-all flush","Saved the game",145)
    finally:server.close()
    (o.out/"result.json").write_text(json.dumps(dict(engine=base["engine"],runs=rows,bags=bags,
        logs={p.name:acceptance.digest(p) for p in o.out.glob("*.log")}),indent=2),"utf8")
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("out","mixed","engine","cache"):parser.add_argument("--"+key,required=True,type=lambda p:Path(p).resolve())
    run(parser.parse_args())

