"""Run the same compiled fixture and author bytes on native Forge/NeoForge and Unity."""
from pathlib import Path
import argparse,hashlib,json,os,re,shutil,subprocess,sys,zipfile
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance

def transcripts(root):
    rows={}
    for platform in ("forge","neo"):
        for host in ("official","unity"):
            path=root/(platform+"-"+host)/"contract.log"
            lines=path.read_text("utf8",errors="replace").splitlines()
            matches=[re.sub(r"\x1b\[[0-9;]*m","",line).strip() for line in lines if "U61 EXT "+platform.upper() in line]
            if len(matches)!=1:raise ValueError((path,len(matches)))
            rows[platform+"-"+host]={"line":matches[0],"logSHA256":acceptance.digest(path)}
    return rows

def setup_fixture(o,platform):
    build=o.out/(platform+"-build");build.mkdir()
    neo=platform=="neo"
    text=(HERE/"AuthorReference.java.in").read_text("utf8")
    annotation=("net.neoforged" if neo else "net.minecraftforge")+".fml.common.Mod"
    registration=("net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class,e->run(e.getServer()));" if neo else
        "net.minecraftforge.event.server.ServerStartedEvent.BUS.addListener(e->run(e.getServer()));")
    source=build/"AuthorReference.java";source.write_text(text.replace("MOD_ANNOTATION",annotation).replace("REGISTER_LISTENER",registration)
        .replace("PLATFORM_CHECKS",platform+"(level,target);"),"utf8")
    libs=[o.sdk/n for n in (("neo.jar","neo-bus.jar","neo-loader.jar","dist.jar") if neo else ("forge.jar","fmlcore.jar","fmlloader.jar","javafmllanguage.jar","bus.jar"))]
    libs+=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    classes=build/"classes";classes.mkdir()
    subprocess.run(["javac","--release","25","-proc:none","-cp",os.pathsep.join(map(str,libs)),"-d",classes,source],check=True)
    fixture=build/"standard-ext-test.jar"
    with zipfile.ZipFile(fixture,"w") as jar:
        jar.writestr(zipfile.ZipInfo("META-INF/"+("neoforge.mods.toml" if neo else "mods.toml")),'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="ext61reference"\nversion="1"\n')
        for c in sorted(classes.rglob("*.class")):jar.writestr(zipfile.ZipInfo(c.relative_to(classes).as_posix()),c.read_bytes())
    return fixture

def run(o):
    o.out.mkdir();receipt={"engine":acceptance.digest(o.engine),"results":{}}
    pins=json.loads((HERE/"originals.json").read_bytes())
    for platform in ("forge","neo"):
        fixture=setup_fixture(o,platform)
        jars=[p for p in o.authors if ("mcw-windows" in p.name)==(platform=="forge")]
        for jar in jars:assert acceptance.digest(jar,"sha512")==pins[jar.name]["sha512"]
        reference=o.forge if platform=="forge" else o.neo
        argfile=next((reference/"libraries"/"net"/("minecraftforge/forge" if platform=="forge" else "neoforged/neoforge")).glob("*/win_args.txt"))
        outputs=[]
        for host in ("official","unity"):
            game=o.out/(platform+"-"+host);mods=game/"mods";mods.mkdir(parents=True)
            for f in (*jars,fixture):shutil.copy2(f,mods/f.name)
            shutil.copy2(o.eula,game/"eula.txt")
            (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
            cmd=["java","-XX:ActiveProcessorCount=4","-Xmx1800m","-Dstdout.encoding=UTF-8"]
            bundle=o.cache/"mojang-server-26.2.jar"
            if host=="official":
                copy=os.link if reference.drive.lower()==game.drive.lower() else shutil.copy2
                shutil.copytree(reference/"libraries",game/"libraries",copy_function=copy)
                for shim in reference.glob("*-shim.jar"):shutil.copy2(shim,game/shim.name)
                cmd+=["@"+argfile.relative_to(reference).as_posix(),"nogui"]
            else:cmd+=["-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
            acceptance.EVIDENCE=game;server=acceptance.Server(game,"contract",o.engine,bundle,o.cache,cmd)
            try:line=server.expect("U61 EXT "+platform.upper(),180)
            finally:server.close()
            outputs.append(re.sub(r"\x1b\[[0-9;]*m","",line.split("U61 EXT ",1)[1]).strip())
        if outputs[0]!=outputs[1]:raise AssertionError((platform,outputs))
        receipt["results"][platform]={"official":outputs[0],"unity":outputs[1],"fixtureSHA256":acceptance.digest(fixture),
            "authors":{p.name:acceptance.digest(p) for p in jars},"referenceArgsSHA256":acceptance.digest(argfile)}
        (o.out/"result.json").write_text(json.dumps(receipt,indent=2),"utf8")
    (o.out/"transcripts.json").write_text(json.dumps(transcripts(o.out),indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("engine","out","sdk","forge","neo","cache","eula"):p.add_argument("--"+k,required=True,type=lambda s:Path(s).resolve())
    p.add_argument("--authors",nargs="+",required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())

