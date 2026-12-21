"""Verify source-context diagnostics, complete-replacement mixins and the shipped Windows launcher."""
import argparse
import json
import os
import shutil
import subprocess
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import compile_jar, acceptance

def run(o):
    o.out.mkdir(parents=True)
    game=o.out/"mod-init";mods=game/"mods";mods.mkdir(parents=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    fixture=compile_jar(o.out/"compile",[HERE/"BadEntrypoint.java",HERE/"ReplacedBreak.java"],[o.engine,*libs],
        {"fabric.mod.json":json.dumps(dict(schemaVersion=1,id="reviewinit",version="1",entrypoints={"main":["qa.review62.BadEntrypoint"]}))},"distinct-source.jar")
    def command(name,args,cwd):
        log=o.out/(name+".log")
        with log.open("wb") as f:
            r=subprocess.run(args,cwd=cwd,stdout=f,stderr=subprocess.STDOUT,timeout=120)
        return r.returncode,log.read_text("utf8",errors="replace")
    code,text=command("replacement",["java","-cp",os.pathsep.join(map(str,[fixture,o.engine,*libs])),"qa.review62.ReplacedBreak"],o.out)
    assert code==0 and "REVIEW_REPLACEMENT_PRESERVED" in text
    shutil.copy2(fixture,mods/fixture.name);shutil.copy2(o.eula,game/"eula.txt")
    (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n")
    bundle=o.cache/"mojang-server-26.2.jar"
    code,text=command("mod-failure",["java","-Dstdout.encoding=UTF-8","-jar",o.engine,"--server-jar",bundle,"--runtime-dir",o.cache,"nogui"],game)
    report=(game/"logs/unity-mod-error.txt").read_text("utf8")
    assert "Standalone ready" not in text and all(token in report for token in (
        "reviewinit","distinct-source.jar","Intentional fixture initialization failure")),report
    game_exit=code
    launcher=o.out/"distribution";launcher.mkdir()
    shutil.copy2(o.engine,launcher/o.engine.name);shutil.copy2(HERE.parents[3]/"Start-Unity.cmd",launcher/"Start-Unity.cmd")
    caller=o.out/"caller";caller.mkdir();shutil.copy2(bundle,caller/"original.jar")
    code,text=command("launcher",["cmd.exe","/d","/c",str(launcher/"Start-Unity.cmd"),"--server-jar","original.jar","--runtime-dir","runtime","--prepare-only"],caller)
    assert code==0 and (caller/"runtime").is_dir(),text[-1200:]
    defaults=o.out/"defaults";defaults.mkdir()
    code,text=command("defaults",["java","-jar",o.engine,"--server-jar",bundle,"--runtime-dir",o.cache,"nogui"],defaults)
    properties=dict(l.split("=",1) for l in (defaults/"server.properties").read_text().splitlines() if "="in l)
    assert properties["server-ip"]=="" and properties["server-port"]=="25565" and "0.6.2-Beta" in properties["motd"]
    (o.out/"result.json").write_text(json.dumps(dict(engine=acceptance.digest(o.engine),mixinPreserved=True,failedModIdentified=True,handledBootstrapExit=game_exit,
        windowsLauncher=True,relativeArguments=True,defaults={k:properties[k] for k in ("server-ip","server-port","motd","online-mode")}),indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","cache","eula","engine"):p.add_argument("--"+k,required=True,type=lambda x:Path(x).resolve())
    run(p.parse_args())
