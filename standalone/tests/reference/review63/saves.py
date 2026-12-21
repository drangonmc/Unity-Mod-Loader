"""Read native entity save layouts and Unity's previous layout in a real server."""
import argparse,json,shutil,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import compile_jar,acceptance

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("out","cache","sdk","engine","eula"):p.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    o=p.parse_args()
    mods=o.out/"mods";mods.mkdir(parents=True);plugins=o.out/"plugins";plugins.mkdir()
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    meta='modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="saveprobe"\nversion="1"\n'
    a=compile_jar(o.out/"mod",[HERE/"SaveProbe.java"],[*(o.sdk/(n+".jar") for n in ("neo","neo-loader","neo-bus","dist")),*libs],{"META-INF/neoforge.mods.toml":meta},"save.jar")
    b=compile_jar(o.out/"plugin",[HERE/"SavePolicy.java"],[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],{"plugin.yml":"name: SavePolicy\nmain: qa.review63.SavePolicy\nversion: '1'\napi-version: '26.2'\nload: STARTUP\n"},"policy.jar")
    shutil.copy2(a,mods/a.name);shutil.copy2(b,plugins/b.name);shutil.copy2(o.eula,o.out/"eula.txt")
    (o.out/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\nlevel-type=minecraft:flat\ngenerate-structures=false\n")
    bundle=o.cache/"mojang-server-26.2.jar";acceptance.EVIDENCE=o.out
    server=acceptance.Server(o.out,"saves",o.engine,bundle,o.cache,["java","-XX:ActiveProcessorCount=3","-Xmx1500m","-Dmc.unity.pluginsDir="+str(plugins),"-Dstdout.encoding=UTF-8","-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"])
    try:line=server.expect("SAVE63 ",100)
    finally:server.close()
    assert "AssertionError" not in (o.out/"saves.log").read_text("utf8",errors="replace")
    (o.out/"result.json").write_text(json.dumps(dict(engine=acceptance.digest(o.engine),observed=line.strip()),indent=2),"utf8")
