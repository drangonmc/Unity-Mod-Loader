"""Compare the same original WorldEdit, WorldGuard and JDBC consumer across real server restarts."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import sqlite3
import subprocess
import sys
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
sys.path.insert(0, str(HERE.parents[1]))
import acceptance


def run(args):
    args.out.mkdir()
    sources = [next(args.plugins.glob(pattern)) for pattern in ("007-worldedit*.jar", "022-worldguard*.jar")]
    classes = args.out / "classes"
    classes.mkdir()
    jars = [*sources, *sorted((ROOT / "standalone/vendor/bukkit").glob("*.jar")), *sorted((args.cache / "libraries").rglob("*.jar"))]
    subprocess.run(["javac","--release","25","-proc:none","-d",classes,"-cp",os.pathsep.join(map(str,jars)),HERE/"PluginCheck.java",HERE/"ClipboardCheck.java"],check=True)
    probe = args.out / "probe.jar"
    with zipfile.ZipFile(probe, "w") as out:
        out.writestr("plugin.yml","name: PluginCheck\nmain: qa.sixty.PluginCheck\nversion: '1'\napi-version: '26.2'\ndepend: [WorldGuard, WorldEdit]\ncommands: {u60profile: {}}\n")
        for p in classes.rglob("*.class"): out.write(p,p.relative_to(classes).as_posix())
    bundle=args.cache/"mojang-server-26.2.jar"
    report={"engine":acceptance.digest(args.engine),"paper":acceptance.digest(args.paper),
            "plugins":{p.name:acceptance.digest(p) for p in (*sources,probe)},"cases":{}}
    for role in ("unity","paper"):
        game=args.out/role
        plugins=game/"plugins"
        plugins.mkdir(parents=True)
        for p in (*sources,probe):shutil.copy2(p,plugins/p.name)
        shutil.copy2(args.eula,game/"eula.txt")
        (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        base=["java","-XX:ActiveProcessorCount=3","-Xmx1800m","-Dstdout.encoding=UTF-8"]
        if role=="paper":
            with zipfile.ZipFile(args.paper) as jar:
                sha,_,name=jar.read("META-INF/download-context").decode().strip().split()
            assert acceptance.digest(bundle)==sha
            (game/"cache").mkdir()
            shutil.copy2(bundle,game/"cache"/name)
            command=[*base,"-jar",str(args.paper),"nogui"]
        else:
            command=[*base,"-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(args.engine),"--server-jar",str(bundle),"--runtime-dir",str(args.cache),"nogui"]
        acceptance.EVIDENCE=game
        for phase in ("write","read"):
            server=acceptance.Server(game,phase,args.engine,bundle,args.cache,command)
            try:
                server.expect(r"Done \(" if role=="paper" else "Standalone ready",180)
                if phase=="write":
                    server.send("forceload add 8 8 13 8")
                    for x,facing in ((8,"east"),(12,"west")):
                        server.send(f"setblock {x} 100 8 minecraft:oak_stairs[facing={facing}]","Changed the block")
                        server.send(f"setblock {x+1} 100 8 minecraft:chest","Changed the block")
                        server.send(f"item replace block {x+1} 100 8 container.4 with "+("diamond 17" if x==8 else "emerald 3"),"Replaced")
                for action in (("write","undo","redo") if phase=="write" else ("read",)):
                    line=server.send("u60profile "+action,"U60 PLUGIN DONE|U61 EDIT FAILED|Exception executing command",35)
                    if "U60 PLUGIN DONE" not in line:raise AssertionError(line)
                    direction,item,count=("west","emerald",3) if action=="undo" else ("east","diamond",17)
                    marker="U61_STATE_"+action
                    payload='Items[{Slot:4b,id:"minecraft:'+item+'",count:'+str(count)+'}]'
                    server.send(f"execute if block 12 100 8 minecraft:oak_stairs[facing={direction}] if data block 13 100 8 {payload} run say {marker}",r"\[Server\] "+marker,10)
            finally:server.close()
            lines=(game/(phase+".log")).read_text("utf8",errors="replace").splitlines()
            assert any("U60 PROFILE "+phase+" UnityCacheProbe" in l for l in lines)
            assert not any("Failed to initialize SQLite profile cache" in l or "Closing mod jars" in l for l in lines)
            files=list((plugins/"WorldGuard").rglob("*.sqlite"))
            for db in files:
                with sqlite3.connect(db.as_uri()+"?mode=ro",uri=True) as conn:
                    if conn.execute("SELECT count(*) FROM sqlite_master WHERE name='uuid_cache'").fetchone()[0]:
                        row=conn.execute("SELECT uuid,name FROM uuid_cache WHERE name=?",("UnityCacheProbe",)).fetchone()
                        assert row and row[0].lower()=="73457f40-b49a-4522-8b73-000000000060"
                        break
            else:raise AssertionError("WorldGuard SQLite table missing")
            edit=next(l.split("U60 EDIT ",1)[1] for l in lines if "U60 EDIT " in l)
            assert edit.startswith("active ") and "facing" in edit,edit
            steps=[l.split("U61 EDIT ",1)[1] for l in lines if "U61 EDIT " in l]
            assert steps==(["pasted","undo","redo"] if phase=="write" else ["persisted"]),steps
            report["cases"][role+"-"+phase]={"profile":row,"database":db.relative_to(game).as_posix(),"worldEdit":edit,"clipboard":steps}
            (args.out/"result.json").write_text(json.dumps(report,indent=2),"utf8")


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("engine","paper","plugins","out","eula","cache"):
        parser.add_argument("--"+key,required=True,type=lambda s:Path(s).resolve())
    run(parser.parse_args())

