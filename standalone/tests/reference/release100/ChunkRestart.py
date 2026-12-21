"""Load a copy of the closed light session without touching the fresh save or changing the observer."""
import argparse,hashlib,json,os,re,shutil,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance

def run(engine,cache,base,out):
    prior=json.loads((base/"result.json").read_bytes())
    assert prior["engine"]==acceptance.digest(engine)
    out.mkdir(parents=True)
    source=base/"instance/server"
    server=out/"instance"
    for name in ("world","mods","plugins"):
        shutil.copytree(source/name,server/name)
    shutil.copyfile(source/"eula.txt",server/"eula.txt")
    props=(source/"server.properties").read_text("utf8")
    props=re.sub(r"(?m)^server-port=\d+$","server-port=0",props)
    assert "server-ip=127.0.0.1" in props and "server-port=0" in props
    (server/"server.properties").write_text(props,"utf8")
    assert acceptance.digest(server/"plugins/light-probe.jar")==prior["observer"]
    assert {p.name:acceptance.digest(p) for p in (server/"mods").glob("*.jar")}==prior["author"]
    acceptance.EVIDENCE=out
    bundle=cache/"mojang-server-26.2.jar"
    args=["java","-XX:ActiveProcessorCount=4","-Xmx2000m","-Djava.io.tmpdir="+str(out),"-XX:-UsePerfData",
          "-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-Dmc.unity.pluginsDir="+str(server/"plugins"),
          "-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(cache),"nogui"]
    # Spawn and forced chunks may already be resident before the observer plugin is enabled.
    # Write a distant marker, release its ticket and check it only after a second boot.
    s=acceptance.Server(server,"prepare",engine,bundle,cache,args)
    try:
        s.expect("Standalone ready",220)
        s.send("forceload add 2048 2048","Marked",20)
        s.send("setblock 2048 201 2048 minecraft:lapis_block","Changed the block",35)
        s.send("save-all flush","Saved the game",120)
        s.send("forceload remove 2048 2048","Unmarked",25)
    finally:
        s.close()
    s=acceptance.Server(server,"restart",engine,bundle,cache,args)
    try:
        s.expect("Standalone ready",220)
        s.send("execute if block 10 200 10 minecraft:stone run say U100_SAVED_FLOOR",r"\[Server\] U100_SAVED_FLOOR",25)
        s.send("forceload add 2048 2048","Marked",20)
        s.send("execute if block 2048 201 2048 minecraft:lapis_block run say U100_REMOTE_CHUNK",r"\[Server\] U100_REMOTE_CHUNK",35)
        s.send("reload","Reloading!",25)
        s.expect("Loaded [0-9]+ recipes",80)
        s.send("setblock 10 200 10 minecraft:granite","Changed the block",20)
        s.send("save-all flush","Saved the game",120)
        line=s.send("light71 persistence","U100_RELOAD .* PASS",25)
        tablesF,tablesN,saves,reads=map(int,re.search(r"tables=(\d+)/(\d+) saves=(\d+) reads=(\d+)",line).groups())
        assert tablesF==tablesN and min(tablesF,saves,reads)>0
    finally:
        s.close()
    text=(out/"restart.log").read_text("utf8",errors="replace")
    assert "Standalone stopped" in text and "Light check failed" not in text
    result=dict(engine=prior["engine"],observer=prior["observer"],tables=[tablesF,tablesN],saves=saves,reads=reads,
                persisted="minecraft:stone",distant="minecraft:lapis_block",write="minecraft:granite",isolatedCopy=True)
    (out/"result.json").write_text(json.dumps(result,indent=2)+"\n","utf8")
    print(result)
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("engine","cache","base","out"):
        p.add_argument("--"+key,type=lambda s:Path(s).resolve(),required=True)
    run(**vars(p.parse_args()))
