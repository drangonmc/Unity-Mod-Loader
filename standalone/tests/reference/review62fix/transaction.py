"""Verify all item-use effects after a Bukkit placement veto in a running NeoForge-compatible session."""
import argparse
import json
import shutil
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import compile_jar, acceptance

def run(o):
    game=o.out;mods=game/"mods";mods.mkdir(parents=True)
    plugins=game/"plugins";plugins.mkdir()
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    sdk=[o.sdk/name for name in ("neo.jar","neo-loader.jar","neo-bus.jar","dist.jar")]
    mod_id, mod_type, policy_type = ("worldpolicyprobe","WorldProbe","WorldPolicy") if o.world else ("transactionprobe","TransactionProbe","TransactionPolicy")
    meta='modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="transactionprobe"\nversion="1"\n'
    fixture=compile_jar(game/"compilemod",[HERE/(mod_type+".java")],[*sdk,*libs],{"META-INF/neoforge.mods.toml":meta.replace("transactionprobe", mod_id)},"probe.jar")
    policy=compile_jar(game/"compileplugin",[HERE/(policy_type+".java")],[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],
        {"plugin.yml":"name: TransactionPolicy\nversion: '1'\nmain: qa.review62.TransactionPolicy\napi-version: '26.2'\n".replace("TransactionPolicy",policy_type)},"policy.jar")
    observer=compile_jar(game/"compileobserver",[HERE/"DeathObserver.java"],[o.engine,*libs],
        {"fabric.mod.json":json.dumps({"schemaVersion":1,"id":"deathobserver","version":"1","entrypoints":{"main":["qa.review62.DeathObserver"]}})},"observer.jar")
    shutil.copy2(observer,mods/observer.name)
    shutil.copy2(fixture,mods/fixture.name);shutil.copy2(policy,plugins/policy.name);shutil.copy2(o.eula,game/"eula.txt")
    (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
    acceptance.EVIDENCE=game;bundle=o.cache/"mojang-server-26.2.jar"
    args=["java","-XX:ActiveProcessorCount=3","-Xmx1400m","-Dstdout.encoding=UTF-8","-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    server=acceptance.Server(game,"transaction",o.engine,bundle,o.cache,args)
    try:
        if o.world: marker=server.expect("WORLD62 protected=true",120)
        else:
            server.expect("REVIEW_PLACEMENT_VETO",120)
            marker=server.expect("TRANSACTION62 block=air hand=3 otherSlot=4 cursor=empty entities=0",10)
    finally:server.close()
    log=(game/"transaction.log").read_text("utf8",errors="replace")
    if o.world:
        assert "WORLD_HORSE_TAMED" in log and "WORLD_WOLF_WILD" in log
        for event in ("BlockIgniteEvent","BlockBurnEvent","BlockSpreadEvent","BlockPistonRetractEvent","HangingPlaceEvent",
                "HangingBreakEvent","HangingBreakByEntityEvent","EntityChangeBlockEvent","PlayerDropItemEvent"):
            assert "WORLD_DENY "+event in log,event
    else: assert log.count("REVIEW_DEATH_NOTIFICATION")==1 and "REVIEW_DIRECT_DAMAGE_AND_HORSE" in log
    (game/"result.json").write_text(json.dumps({"engine":acceptance.digest(o.engine),"mod":acceptance.digest(fixture),"plugin":acceptance.digest(policy),"observed":marker.strip(),"logSHA256":acceptance.digest(game/"transaction.log")},indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","engine","eula","sdk","cache"):p.add_argument("--"+k,type=lambda s:Path(s).resolve(),required=True)
    p.add_argument("--world",action="store_true")
    run(p.parse_args())
