"""Offline MC 26.2 author adapter tests. Uses only a private localhost server, no clients."""
import argparse
import json
import os
import shutil
import sys
import time
from pathlib import Path

HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import acceptance,compile_jar


def run(o):
    o.out.mkdir(parents=True,exist_ok=False)
    work=o.out/"instance"
    mods=work/"mods"
    mods.mkdir(parents=True)
    plugins=work/"plugins"
    plugins.mkdir()
    engine=o.engine
    result={"engine":acceptance.digest(engine),"minecraft":"26.2","authors":{},"phases":{}}
    for metadata in ("storage-version.json","toms-version.json"):
        info=json.loads((o.metadata/metadata).read_bytes())
        file,=[f for f in info["files"] if (o.mods/f["filename"]).is_file()]
        path=o.mods/file["filename"]
        sha=acceptance.digest(path,"sha512")
        assert sha==file["hashes"]["sha512"],path
        shutil.copy2(path,mods/path.name)
        assert acceptance.digest(mods/path.name,"sha512")==sha
        result["authors"][path.name]={"sha512":sha,"versionId":info["id"]}
    libs=[engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),
          o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    source=HERE/"TransferMachines.java"
    probe=compile_jar(o.out/"observer",[source],libs,
        {"plugin.yml":"name: TransferMachines\napi-version: '26.2'\nversion: '1'\nmain: qa.review71.TransferMachines\ncommands: {route71: {}}\n"},"observer.jar")
    shutil.copy2(probe,plugins/probe.name)
    result.update(observer=acceptance.digest(probe),source=acceptance.digest(source))
    shutil.copy2(o.eula,work/"eula.txt")
    (work/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\ndifficulty=peaceful\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n",encoding="utf8")
    bundle=o.cache/"mojang-server-26.2.jar"
    runtime=o.out/"cache"
    runtime.mkdir()
    args=["java","-XX:ActiveProcessorCount=3","-Xmx1800m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8",
          "-Djava.io.tmpdir="+str(o.out),"-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(engine),
          "--server-jar",str(bundle),"--runtime-dir",str(runtime),"nogui"]
    acceptance.EVIDENCE=o.out
    for phase in ("fresh","restart"):
        s=acceptance.Server(work,phase,engine,bundle,runtime,args)
        rows=[]
        def check(action,marker):
            line=s.send("route71 "+action,"U71_EDGE",30)
            assert marker in line,line
            rows.append(line.split("U71_EDGE ",1)[1])
        try:
            s.expect("Standalone ready",360)
            s.send("forceload add 0 0 31 31")
            if phase=="fresh":
                s.send("fill 6 200 6 26 200 13 stone","filled",20)
                s.send("fill 6 201 6 26 203 13 air")
                for x,name in [(8,"storagedrawers:compacting_drawers_3"),(10,"storagedrawers:oak_full_drawers_1"),
                               (12,"storagedrawers:oak_full_drawers_1"),(15,"minecraft:barrel"),(14,"toms_storage:inventory_connector")]:
                    s.send(f"setblock {x} 201 10 {name}","Changed the block",15)
                s.send("item replace block 15 201 10 container.0 with minecraft:amethyst_shard 64","Replaced",15)
                time.sleep(3)
                check("compact","compressed initial=2/18/162 final=1/9/81")
                check("void","abort=64 accepted=64 bulk=23 source=0")
                check("stage","direct staged=7 before=0")
                s.send("setblock 7 201 12 stone","Changed the block")
                check("finish","direct committed=7")
                check("stage","direct staged=7 before=0")
                s.send("setblock 12 201 10 air","Changed the block")
                s.send("setblock 12 201 10 storagedrawers:oak_full_drawers_1","Changed the block")
                check("stale","direct replaced=true rejected=true new=0")
            else:
                time.sleep(3)
                check("restored","source=0 replacement=0 retained=7")
            for x in (8,10,12,15):
                line=s.send(f"data get block {x} 201 10","following block data:",20)
                rows.append(line.split("following block data:",1)[1].strip())
            s.send("save-all flush","Saved the game",120)
        finally:
            s.close()
        result["phases"][phase]=rows
        (o.out/(phase+".json")).write_text(json.dumps(rows,indent=2),encoding="utf8")
    (o.out/"result.json").write_text(json.dumps(result,indent=2)+"\n",encoding="utf8")
    print("PASS transfer machines",result["engine"])


if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("engine","cache","eula","mods","metadata","out"):
        p.add_argument("--"+name,type=lambda text:Path(text).resolve(),required=True)
    run(p.parse_args())
