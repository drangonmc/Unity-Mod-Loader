"""Compile one ordinary mod per upstream SDK and execute identical bytes on native and Unity."""
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance

def fixture(o):
    neo=o.platform=="neo"
    sdk=[o.sdk/n for n in (("neo.jar","neo-loader.jar","neo-bus.jar","dist.jar") if neo else ("forge.jar","fmlcore.jar","fmlloader.jar","javafmllanguage.jar","bus.jar","dist.jar"))]
    common=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    text=(HERE/"MiningContract.java.in").read_text("utf8")
    events=("net.neoforged.neoforge.event.entity.player.PlayerEvent" if neo else "net.minecraftforge.event.entity.player.PlayerEvent")
    bus="net.neoforged.neoforge.common.NeoForge.EVENT_BUS" if neo else ""
    hooks=[]
    for type_,callback in [(events+".HarvestCheck","e->{if(denyTool)e.setCanHarvest(false);}"),(events+".BreakSpeed","e->{if(speed && e.getPosition().isPresent())e.setNewSpeed(e.getOriginalSpeed()*2);}"),
            (("net.neoforged.neoforge" if neo else "net.minecraftforge")+".event.server.ServerStartedEvent","e->run(e.getServer())")]:
        hooks.append(f"{bus}.addListener({type_}.class,{callback});" if neo else f"{type_}.BUS.addListener({callback});")
    tokens={"MOD_ANNOTATION":("net.neoforged" if neo else "net.minecraftforge")+".fml.common.Mod",
            "CONSTRUCTOR_ARGS":"net.neoforged.bus.api.IEventBus bus" if neo else "net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext ctx",
            "SIDE_CHECK":o.platform+"(p,level,target,tool)","EXPECTED_RESET":str(not neo).lower(),"REGISTER_EVENTS":"\n".join(hooks),
            "STATE_INTERFACE":'"'+("net.neoforged.neoforge.common.extensions.IBlockStateExtension" if neo else "net.minecraftforge.common.extensions.IForgeBlockState")+'"'}
    pack="net.neoforged.neoforge" if neo else "net.minecraftforge"
    tokens["REGISTER_PROBES"]=(f'var register={pack}.registries.DeferredRegister.create(Registries.ITEM,"miningcheck");\n'
        'register.register("tool",()->new ProbeItem(properties("tool").durability(12)));\n'
        'register.register("energy",()->new ProbeItem(properties("energy")));\n'
        +("register.register(bus);" if neo else "register.register(ctx.getModBusGroup());"))
    tokens["REGISTER_PROBES"]+=(
        f'var blocks={pack}.registries.DeferredRegister.create(Registries.BLOCK,"miningcheck");'
        'blocks.register("loot",()->new LootBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK,Identifier.parse("miningcheck:loot")))));'
        +("blocks.register(bus);" if neo else "blocks.register(ctx.getModBusGroup());"))
    tokens["POLICY_CHECK"]=(
        'var at=target.east(12);level.setBlockAndUpdate(at,stone);'
        'var event=net.neoforged.neoforge.common.CommonHooks.fireBlockBreak(level,GameType.SURVIVAL,p,at,stone);'
        'check(event.isCanceled(),"secondary block policy");System.out.println("MINING61_POLICY cancelled=true");'
        if neo else "")
    for key,value in tokens.items():text=text.replace(key,value)
    file=o.out/"MiningContract.java";file.write_text(text,"utf8")
    classes=o.out/"classes";classes.mkdir()
    subprocess.run(["javac","--release","25","-proc:none","-cp",os.pathsep.join(map(str,sdk+common)),"-d",classes,file],check=True)
    jar=o.out/"miningcheck.jar"
    toml='modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="miningcheck"\nversion="1"\n'
    if neo:
        for id,kind in (("minecraft","required"),("optionalmod","optional"),("incompatiblemod","incompatible"),("discouragedmod","discouraged"),("tinyredstone","required"),("explicittrue","optional")):
            toml+=f'[[dependencies.miningcheck]]\nmodId="{id}"\ntype="{kind}"\nversionRange="[0,)"\nordering="NONE"\nside="BOTH"\n'
            if id=="tinyredstone":toml+="mandatory=false\n"
            if id=="explicittrue":toml+="mandatory=true\n"
    with zipfile.ZipFile(jar,"w")as z:
        z.writestr(zipfile.ZipInfo("META-INF/"+("neoforge.mods.toml" if neo else "mods.toml")),toml)
        z.writestr(zipfile.ZipInfo("pack.mcmeta"),json.dumps({"pack":{"description":"Mining contract","min_format":1,"max_format":150}}))
        z.writestr(zipfile.ZipInfo("data/miningcheck/loot_table/blocks/loot.json"),json.dumps({"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:coal"}]}]}))
        for p in sorted(classes.rglob("*.class")):z.writestr(zipfile.ZipInfo(p.relative_to(classes).as_posix()),p.read_bytes())
    return jar

def policy(o,game):
    classes=o.out/"plugin-classes";classes.mkdir()
    src=HERE/"MiningPolicy.java"
    libs=[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*sorted((o.cache/"libraries").rglob("*.jar"))]
    subprocess.run(["javac","--release","25","-proc:none","-cp",os.pathsep.join(map(str,libs)),"-d",classes,src],check=True)
    plugins=game/"plugins";plugins.mkdir()
    with zipfile.ZipFile(plugins/"mining-policy.jar","w")as z:
        z.writestr("plugin.yml","name: MiningPolicy\nmain: qa.mining61.MiningPolicy\nversion: '1'\napi-version: '1.21'\nload: STARTUP\n")
        for p in classes.rglob("*.class"):z.write(p,p.relative_to(classes).as_posix())

def pair(o,jar,marker,hosts,configure):
    receipt=dict(engine=acceptance.digest(o.engine),platform=o.platform,fixture=acceptance.digest(jar),authors={p.name:acceptance.digest(p,"sha512") for p in o.author},hosts={})
    for host in hosts:
        game=o.out/host;mods=game/"mods";mods.mkdir(parents=True)
        for p in (jar,*o.author):shutil.copy2(p,mods/p.name)
        shutil.copy2(o.eula,game/"eula.txt")
        (game/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        bundle=o.cache/"mojang-server-26.2.jar"
        args=["java","-XX:ActiveProcessorCount=3","-Xmx1800m","-Dstdout.encoding=UTF-8"]
        args.extend(getattr(o,"testJvmArgs",()))
        if host=="official":
            shutil.copytree(o.reference/"libraries",game/"libraries",copy_function=os.link if o.reference.drive==game.drive else shutil.copy2)
            for shim in o.reference.glob("*-shim.jar"):shutil.copy2(shim,game/shim.name)
            path=next((game/"libraries/net"/("neoforged/neoforge" if o.platform=="neo" else "minecraftforge/forge")).glob("*/win_args.txt"))
            args+=["@"+path.relative_to(game).as_posix(),"nogui"]
        else:
            args+=configure(host,game)
            args+=["-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
        acceptance.EVIDENCE=game
        server=acceptance.Server(game,"contract",o.engine,bundle,o.cache,args)
        try:line=server.expect(marker+" ",150)
        finally:server.close()
        result=re.sub(r"\x1b\[[0-9;]*m","",line.split(marker+" ",1)[1]).strip()
        receipt["hosts"][host]=dict(result=result,logSHA256=acceptance.digest(game/"contract.log"))
    assert len({r["result"] for r in receipt["hosts"].values()})==1,receipt
    return receipt
def run(o):
    o.out.mkdir(parents=True);jar=fixture(o)
    def configure(host,game):
        if o.platform!="neo":return []
        policy(o,game)
        return ["-Dunity.qa.miningMetadata=true","-Dmc.unity.pluginsDir="+str(game/"plugins")]
    receipt=pair(o,jar,"MINING61_RESULT",("official","unity"),configure)
    if o.platform=="neo":
        lines=(o.out/"unity/contract.log").read_text("utf8").splitlines()
        receipt["protection"]=next(s.split("MINING61_POLICY ",1)[1] for s in lines if "MINING61_POLICY " in s)
        assert any("MINING61_BUKKIT denied" in s for s in lines)
        receipt["metadata"]=next(s.split("MINING61_METADATA ",1)[1] for s in lines if "MINING61_METADATA " in s)
    (o.out/"result.json").write_text(json.dumps(receipt,indent=2),"utf8")
    print(receipt["hosts"])

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("engine","out","sdk","reference","cache","eula"):p.add_argument("--"+k,required=True,type=lambda s:Path(s).resolve())
    p.add_argument("--platform",choices=("neo","forge"),required=True)
    p.add_argument("--author",action="append",type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
