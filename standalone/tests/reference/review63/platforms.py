"""A Fabric provider and consumer, a Forge and a NeoForge mod declare and synchronize distinct registries."""
import argparse,json,shutil,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import compile_jar,acceptance

def run(o):
    game=o.out;mods=game/"mods";mods.mkdir(parents=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    mcapi=sorted(o.fabric.glob("fabric-*.jar"))
    meta={"schemaVersion":1,"id":"aliasprovider","version":"1.2.3","provides":["reviewalias"],"languageAdapters":{"optionalprovider":"qa.review63.TestAdapter"},"environment":"","depends":{"java":"25","aliasconsumer":"*","fabric":"*"},"entrypoints":{"main":["qa.review63.FabricSide"]}}
    entries={"fabric.mod.json":json.dumps(meta),"data/review63/proof.txt":"only once"}
    for name in ["forge","fabric","neo"]:entries[f"data/world/review63/{name}/sample.json"]='"marker"'
    fabric=compile_jar(game/"compile-fabric",[HERE/"FabricSide.java",HERE/"TestAdapter.java"],[*mcapi,*libs],entries,"fabric-registry.jar")
    shutil.copy2(fabric,mods/fabric.name)
    with zipfile.ZipFile(mods/"aliasconsumer.jar","w")as jar:
        jar.writestr("fabric.mod.json",json.dumps({"schemaVersion":1,"id":"aliasconsumer","version":"1","depends":{"reviewalias":">=1.2.0","fabric-convention-tags-v2":"*"}}))
    for side,names in [("Forge",["forge","fmlloader","fmlcore","javafmllanguage","bus"]),("Neo",["neo","neo-loader","neo-bus"])]:
        desc="mods.toml" if side=="Forge" else "neoforge.mods.toml"
        metadata=f'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="{side.lower()}regprobe"\nversion="1"\n'
        jar=compile_jar(game/("compile-"+side),[HERE/(side+"Side.java")],[*(o.sdk/(n+".jar") for n in [*names,"dist"]),*libs],
            {"META-INF/"+desc:metadata,"data/review63/"+side.lower()+"-proof.txt":"one"},side+".jar")
        shutil.copy2(jar,mods/jar.name)
    bundle=o.cache/"mojang-server-26.2.jar";shutil.copy2(o.eula,game/"eula.txt")
    (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
    acceptance.EVIDENCE=game;s=acceptance.Server(game,"registry",o.engine,bundle,o.cache)
    try:
        marker=s.expect("U63_REGISTRIES",145)
        s.expect("Standalone ready",90)
        s.send("reload","Reloading");s.expect("U63_NEO_RELOAD",70)
    finally:s.close()
    log=(game/"registry.log").read_text("utf8",errors="replace")
    counts={n:log.count("U63_"+n+"_RELOAD") for n in ("FABRIC","NEO")}
    assert min(counts.values())>=2,counts
    (game/"result.json").write_text(json.dumps(dict(engine=acceptance.digest(o.engine),source=marker.strip(),calls=counts,mods={p.name:acceptance.digest(p) for p in mods.glob("*.jar")}),indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","engine","cache","sdk","fabric","eula"):p.add_argument("--"+k,type=lambda x:Path(x).resolve(),required=True)
    run(p.parse_args())
