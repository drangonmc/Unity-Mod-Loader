"""Run one ordinary author-style test mod on the official NeoForge server and Unity."""
from pathlib import Path
import argparse,hashlib,json,os,shutil,subprocess,sys,zipfile
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance

def run(o):
    o.out.mkdir()
    classes=o.out/"classes";classes.mkdir()
    cp=os.pathsep.join(map(str,[o.sdk/"neo.jar",o.sdk/"neo-loader.jar",o.sdk/"neo-bus.jar",o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]))
    subprocess.run(["javac","--release","25","-proc:none","-cp",cp,"-d",classes,HERE/"CommandContract.java"],check=True)
    jar=o.out/"commandcontract.jar"
    with zipfile.ZipFile(jar,"w") as z:
        z.writestr("META-INF/neoforge.mods.toml",'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="commandcontract"\nversion="1"\n')
        for p in classes.rglob("*.class"):z.write(p,p.relative_to(classes).as_posix())
    results={}
    for host in ("reference","unity"):
        game=o.out/host
        mods=game/"mods";mods.mkdir(parents=True)
        shutil.copy2(jar,mods/jar.name);shutil.copy2(o.eula,game/"eula.txt")
        (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=2\nsimulation-distance=2\nlevel-type=minecraft:flat\ngenerate-structures=false\n")
        command=["java","-Xmx1800m","-XX:ActiveProcessorCount=4","-Dstdout.encoding=UTF-8"]
        bundle=o.cache/"mojang-server-26.2.jar"
        if host=="reference":
            shutil.copytree(o.reference/"libraries",game/"libraries")
            command+=["@libraries/net/neoforged/neoforge/26.2.0.93/win_args.txt","nogui"]
        else:command+=["-jar",o.engine,"--server-jar",bundle,"--runtime-dir",o.cache,"nogui"]
        acceptance.EVIDENCE=game
        server=acceptance.Server(game,"commands",o.engine,bundle,o.cache,command)
        try:line=server.expect("U61 REFERENCE",180)
        finally:server.close()
        assert "U61 cancelled with cause" in (game/"commands.log").read_text("utf8",errors="replace")
        results[host]=line.split("U61 REFERENCE ",1)[1].strip()
    assert results["unity"]==results["reference"]=="originalGold=true replacementGold=false exceptionExecuted=true",results
    summary={"engine":acceptance.digest(o.engine),"fixture":acceptance.digest(jar),"reference":"NeoForge 26.2.0.93 unmodified server","cases":results}
    (o.out/"result.json").write_text(json.dumps(summary,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("out","engine","sdk","cache","eula","reference"):p.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())

