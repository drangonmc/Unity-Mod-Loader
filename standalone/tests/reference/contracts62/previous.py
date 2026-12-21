"""Compare identical Fabric + Bukkit inputs against the previous release candidate."""
import json,os,shutil,sys
from pathlib import Path
from types import SimpleNamespace
from compare import auxiliary,compile_jar,harness,acceptance,HERE

def compare(o,expected):
    o.out.mkdir(parents=True)
    libs,fab,reader,_=auxiliary(o)
    sdk=[o.sdk/n for n in ("neo.jar","neo-loader.jar","neo-bus.jar","dist.jar")]
    jar=compile_jar(o.out/"probe",[HERE/"Previous.java"],[*sdk,*libs],
        {"META-INF/neoforge.mods.toml":'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="previous62"\nversion="1"\n'},"previous62.jar")
    out={"inputs":{p.name:acceptance.digest(p) for p in (jar,fab,reader)},"engine":acceptance.digest(o.engine),"cases":{}}
    for host in ("bare","reader"):
        def setup(_,game):
            shutil.copy2(fab,game/"mods"/fab.name)
            if host=="reader":
                (game/"plugins").mkdir();shutil.copy2(reader,game/"plugins"/reader.name)
            return ["-Dmc.unity.pluginsDir="+str(game/"plugins")]
        receipt=harness.pair(o,jar,"B62_PREVIOUS",(host,),setup)
        out["cases"][host]=receipt["hosts"][host]
        actual=json.loads(out["cases"][host]["result"])
        if actual!=expected[host]:raise AssertionError((host,actual,expected))
    (o.out/"result.json").write_text(json.dumps(out,indent=2),"utf8")
