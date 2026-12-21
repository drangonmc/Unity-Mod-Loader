"""Start original Fabric KnotServer and Unity using identical Fabric entrypoints."""
import argparse,hashlib,json,os,shutil,sys,urllib.request,zipfile
from pathlib import Path
from compare import auxiliary,compile_jar,acceptance,HERE

def run(o):
    o.out.mkdir(parents=True)
    libs,ore,_,_=auxiliary(o)
    profile=json.loads(o.profile.read_bytes());native=[]
    for lib in profile["libraries"]:
        g,a,v=lib["name"].split(":");name=f"{a}-{v}.jar";target=o.out/name
        url=lib["url"]+g.replace(".","/")+"/"+a+"/"+v+"/"+name
        want=lib.get("sha256")
        if not want:want=urllib.request.urlopen(url+".sha256",timeout=25).read().decode().split()[0]
        for folder in [HERE.parents[2]/"lib",HERE.parents[2]/"vendor",o.profile.parent/"fabric-libraries"]:
            src=folder/name
            if src.exists() and acceptance.digest(src)==want:
                shutil.copy2(src,target);break
        else:target.write_bytes(urllib.request.urlopen(url,timeout=30).read())
        assert acceptance.digest(target)==want;native.append(target)
    umbrella=HERE.parents[2]/"vendor/fabric-api-0.161.0+26.2.jar"
    with zipfile.ZipFile(umbrella)as z:
        parts=[]
        for name in z.namelist():
            if name.endswith(".jar"):
                f=o.out/Path(name).name;f.write_bytes(z.read(name));parts.append(f)
    driver=compile_jar(o.out/"tick",[HERE/"FabricServerCheck.java"],[*native,*parts,*libs],
        {"fabric.mod.json":json.dumps(dict(schemaVersion=1,id="fabricsrvcheck",version="1",entrypoints={"main":["qa.fabricserver62.FabricServerCheck"]}))},"fabricsrvcheck.jar")
    result={"engine":acceptance.digest(o.engine),"profileSHA256":acceptance.digest(o.profile),"nativeLibraries":{p.name:acceptance.digest(p)for p in native},
            "mods":{p.name:acceptance.digest(p)for p in (ore,driver,umbrella)},"hosts":{}}
    for host in ("fabric","unity"):
        game=o.out/host;mods=game/"mods";mods.mkdir(parents=True)
        for p in (ore,driver,umbrella):shutil.copy2(p,mods/p.name)
        shutil.copy2(o.eula,game/"eula.txt");(game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        bundle=o.cache/"mojang-server-26.2.jar";args=["java","-Xmx1800m","-XX:ActiveProcessorCount=4","-Dstdout.encoding=UTF-8"]
        if host=="fabric":args+=["-Dfabric.gameJarPath="+str(libs[0]),"-cp",os.pathsep.join(map(str,[*native,*libs])),profile["mainClass"],"nogui"]
        else:args+=["-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
        acceptance.EVIDENCE=game;s=acceptance.Server(game,"direct",o.engine,bundle,o.cache,args)
        try:line=s.expect("FABRIC62_NATIVE ",150)
        finally:s.close()
        result["hosts"][host]={"observed":line.split("FABRIC62_NATIVE ",1)[1].strip(),"logSHA256":acceptance.digest(game/"direct.log")}
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","engine","cache","sdk","eula","profile"):p.add_argument("--"+k,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
