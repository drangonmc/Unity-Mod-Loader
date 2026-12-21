"""Report strict-mode compatibility of the original LuckPerms plugin, including independent event gaps."""
import argparse
import json
import shutil
import sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance

def run(o):
    plugins=o.out/"plugins";plugins.mkdir(parents=True)
    shutil.copy2(o.plugin,plugins/o.plugin.name);shutil.copy2(o.eula,o.out/"eula.txt")
    (o.out/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
    bundle=o.cache/"mojang-server-26.2.jar";acceptance.EVIDENCE=o.out
    command=["java","-XX:ActiveProcessorCount=2","-Xmx1400m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-Dmc.unity.strictBukkitEvents=true","-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    server=acceptance.Server(o.out,"strict",o.engine,bundle,o.cache,command)
    try:
        server.expect("Standalone ready",160)
        server.send("list","players online|players? online|There are",15)
    finally:server.close()
    log=(o.out/"strict.log").read_text("utf8",errors="replace")
    rejects = [line for line in log.splitlines() if "IllegalPluginAccessException:" in line]
    assert all("AsyncPlayerPreLoginEvent" not in line and "PlayerLoginEvent" not in line for line in rejects)
    enabled = "Enabled LuckPerms" in log
    if not enabled: assert rejects and any("AsyncTabCompleteEvent" in line for line in rejects),rejects
    (o.out/"result.json").write_text(json.dumps(dict(engine=acceptance.digest(o.engine),plugin=o.plugin.name,
        sha512=acceptance.digest(o.plugin,"sha512"),strict=True,luckPermsEnabled=enabled,
        rejectedEvents=rejects,serverReady=True),ensure_ascii=False,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("engine","plugin","out","cache","eula"):p.add_argument("--"+k,required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())
