"""Loopback-only authenticated RCON and dedicated cross-world teleport through a hidden real client."""
import argparse
import json
import secrets
import shutil
import socket
import struct
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parents[1])]
from compare import compile_jar, acceptance
import content
from gameplay import eventually

def port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1",0));return sock.getsockname()[1]

def rcon(channel, identifier, kind, text):
    payload=struct.pack("<ii",identifier,kind)+text.encode()+b"\x00\x00"
    channel.sendall(struct.pack("<i",len(payload))+payload)
    def read(n):
        data=b""
        while len(data)<n:
            chunk=channel.recv(n-len(data))
            if not chunk:raise EOFError("RCON connection closed")
            data+=chunk
        return data
    size,=struct.unpack("<i",read(4))
    assert 10<=size<=65536,size
    answer=read(size)
    response_id,reply_kind=struct.unpack("<ii",answer[:8])
    assert response_id==identifier and reply_kind in (0,2)
    return answer[8:-2].decode()

def run(o):
    game=o.out/"server";plugins=game/"plugins"; plugins.mkdir(parents=True)
    jar=compile_jar(o.out/"compile",[HERE/"TransitPolicy.java"],sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),
        {"plugin.yml":"name: TransitPolicy\nversion: '1'\napi-version: '26.2'\nmain: qa.review62.TransitPolicy\n"},"transit.jar")
    shutil.copy2(jar,plugins/jar.name);shutil.copy2(o.eula,game/"eula.txt")
    game_port=port();admin_port=port()
    while admin_port==game_port:admin_port=port()
    secret=secrets.token_hex(16)
    (game/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={game_port}\nenable-rcon=true\nrcon.port={admin_port}\nrcon.password={secret}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\n")
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    bundle=o.cache/"mojang-server-26.2.jar";engine=next(o.build.glob("unity-loader*.jar"))
    cmd=["java","-Xmx1700m","-XX:ActiveProcessorCount=3","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-Dmc.unity.strictBukkitEvents=true","-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    s=acceptance.Server(game,"transit",engine,bundle,o.cache,cmd)
    try:
        s.expect("Standalone ready",150)
        with socket.create_connection(("127.0.0.1",admin_port),timeout=25) as chan:
            rcon(chan,1,3,secret)
            rcon(chan,2,2,"say RCON_DENIED");s.expect("TRANSIT_RCON_CANCELED",15)
            rcon(chan,3,2,"review-rcon");s.expect("RCON_ALLOWED",15)
        cg=o.out/"client";native=cg/"unity-mods";native.mkdir(parents=True)
        shutil.copy2(o.build/"unity-client-witness.jar",native)
        shutil.copy2(o.options,cg/"options.txt")
        client=content.Window(o.cache/"client-home",cg,"transit",game_port,engine,"TransitWitness")
        try:
            first=client.act("status",timeout=160)
            assert not first["visible"] and first["remote"] and first["world"]=="minecraft:overworld"
            for old,new in [("overworld","the_nether"),("the_nether","overworld")]:
                s.send(f"execute in minecraft:{new} run tp TransitWitness 1.5 160 1.5")
                s.expect(f"TRANSIT_WORLD minecraft:{old} -> minecraft:{new}",35)
                eventually(lambda:client.act("status"),lambda v:v["world"]=="minecraft:"+new,30)
        finally:client.close()
    finally:s.close()
    log=(o.out/"transit.log").read_text("utf8",errors="replace")
    assert "TRANSIT_PRELOGIN TransitWitness" in log and "TRANSIT_LOGIN TransitWitness" in log
    assert "[Rcon] RCON_DENIED" not in log and "IllegalPluginAccessException" not in log
    (o.out/"result.json").write_text(json.dumps(dict(engine=acceptance.digest(engine),plugin=acceptance.digest(jar,"sha512"),strictLoginEvents=True,
        rconCancel=True,rconRewrite=True,worlds=["minecraft:overworld","minecraft:the_nether","minecraft:overworld"],gpu=first["gpu"]),indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","cache","eula","build","options"):p.add_argument("--"+k,required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())
