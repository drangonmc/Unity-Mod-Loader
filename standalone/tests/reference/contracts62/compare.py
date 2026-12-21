"""Compile platform controls against the pinned SDK. Use the very same binary on both servers."""
import argparse,json,os,shutil,subprocess,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
from mining61 import platform as harness
import acceptance

def compile_jar(folder,sources,classpath,entries,filename):
    folder.mkdir(exist_ok=True,parents=True)
    classes=folder/"classes";classes.mkdir()
    subprocess.run(["javac","--release","25","-proc:none","-cp",os.pathsep.join(map(str,classpath)),"-d",classes,*sources],check=True)
    jar=folder/filename
    with zipfile.ZipFile(jar,"w")as z:
        for n,s in entries.items():z.writestr(zipfile.ZipInfo(n),s)
        for p in sorted(classes.rglob("*.class")):z.writestr(zipfile.ZipInfo(p.relative_to(classes).as_posix()),p.read_bytes())
    return jar

def auxiliary(o):
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    fabric=compile_jar(o.out/"fabric",[HERE/"FabricOre.java"],[o.engine,*libs],{"fabric.mod.json":json.dumps(dict(schemaVersion=1,id="surfacefabric",name="Fabric XP control",version="1",entrypoints={"main":["qa.surfacefabric.FabricOre"]})),
        "data/surfacefabric/recipe/emerald.json":json.dumps({"type":"minecraft:crafting_shapeless","ingredients":["surfacefabric:token"],"result":{"id":"minecraft:emerald","count":1}})},"surfacefabric.jar")
    plugin=compile_jar(o.out/"plugin",[HERE/"ReaderPlugin.java"],[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*libs],{"plugin.yml":"name: ReadXP\nmain: qa.surface62.ReaderPlugin\nversion: '1'\napi-version: '1.21'\nload: STARTUP\n"},"readxp.jar")
    marker=compile_jar(o.out/"marker",[HERE/"MixedMarker.java"],[o.sdk/"neo-loader.jar",*libs],
        {"META-INF/neoforge.mods.toml":'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="mixedmarker62"\nversion="1"\n'},"mixedmarker62.jar")
    return libs,fabric,plugin,marker

def build(o,libs):
    neo=o.platform=="neo";base="net.neoforged.neoforge" if neo else "net.minecraftforge"
    sdk=[o.sdk/n for n in (("neo.jar","neo-loader.jar","neo-bus.jar","dist.jar") if neo else ("forge.jar","fmlcore.jar","fmlloader.jar","javafmllanguage.jar","bus.jar","dist.jar"))]
    regs=f'var blocks={base}.registries.DeferredRegister.create(Registries.BLOCK,"surfacecheck");var items={base}.registries.DeferredRegister.create(Registries.ITEM,"surfacecheck");'
    regs+='blocks.register("surface",Surface::new);items.register("token",Token::new);'
    regs+=('blocks.register(bus);items.register(bus);' if neo else '''blocks.register(ctx.getModBusGroup());items.register(ctx.getModBusGroup());
        net.minecraftforge.registries.RegisterEvent.getBus(ctx.getModBusGroup()).addListener(event->{
            if(event.getRegistryKey().equals(Registries.BLOCK)){
                var id=bk("cage");event.<Block>getForgeRegistry().register(id.identifier(),registeredCage());
            }
        });''')
    events=('net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class,e->schedule(e.getServer()));net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class,e->ready());' if neo else 'net.minecraftforge.event.server.ServerStartedEvent.BUS.addListener(e->schedule(e.getServer()));net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(e->ready());')
    tokens={"MOD":("net.neoforged" if neo else "net.minecraftforge")+".fml.common.Mod","CTOR":"net.neoforged.bus.api.IEventBus bus" if neo else "net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext ctx","REGISTRATION":regs,"EVENTS":events,
        "STATE_EXT":base+".common.extensions."+("IBlockStateExtension" if neo else "IForgeBlockState"),"SPAWNER_TEST":"spawner==0" if neo else "spawner>=15 && spawner<=43","SPAWNER_KIND":"zero" if neo else "15..43",
        "FIRST_QUERIES":"1" if neo else "0","NATIVE_HARVEST":"harvest==9" if neo else "harvest==0",
        "PRIMARY_CHECK":'''var primary=EnchantmentHelper.getAvailableEnchantmentResults(20,stack,Stream.of(silk,fortune));
        require(primary.size()==1 && primary.getFirst().enchantment().is(Enchantments.SILK_TOUCH),"primary "+primary);''' if neo else '',
        "FABRIC_TEST":"FabricChecks.run(level,p);","REGISTRY_CHECK":"" if neo else "verifyForgeRegistration(level,p,pos,pick);"}
    text=(HERE/"SurfaceContract.java.in").read_text("utf8")
    for key in sorted(tokens,key=len,reverse=True):text=text.replace("@MOD(" if key=="MOD" else key,("@"+tokens[key]+"(") if key=="MOD" else tokens[key])
    path=o.out/"SurfaceContract.java";path.write_text(text,"utf8")
    toml='modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="surfacecheck"\nversion="1"\n'
    return compile_jar(o.out/"fixture",[path,HERE/"FabricChecks.java"],[*sdk,*libs],{"META-INF/"+("neoforge.mods.toml" if neo else "mods.toml"):toml},"surfacecheck.jar")

def run(o):
    o.out.mkdir(parents=True)
    libs,fab,plugin,marker=auxiliary(o)
    def configure(host,game):
        shutil.copy2(fab,game/"mods"/fab.name)
        if o.platform=="forge" and host in ("unity","unity-full"):shutil.copy2(marker,game/"mods"/marker.name)
        if host in ("unity","unity-full"):
            (game/"plugins").mkdir();shutil.copy2(plugin,game/"plugins"/plugin.name)
        if host=="unity-full":
            umbrella=HERE.parents[2]/"vendor/fabric-api-0.161.0+26.2.jar";shutil.copy2(umbrella,game/"mods"/umbrella.name)
        return ["-Dunity.qa.mixedForge="+str(o.platform=="forge" and host in ("unity","unity-full")).lower(),"-Dunity.qa.contracts62=true","-Dunity.qa.reader="+str(host in ("unity","unity-full")).lower(),"-Dmc.unity.pluginsDir="+str(game/"plugins")]
    if o.author:o.testJvmArgs=["-Dunity.qa.author62=true"]
    fixture=build(o,libs)
    result=harness.pair(o,fixture,"U62_MATCH",("official","unity-bare","unity","unity-full"),configure)
    for host,row in result["hosts"].items():
        lines=(o.out/host/"contract.log").read_text("utf8",errors="replace").splitlines()
        if o.author:row["authorChecks"]=next(l.split("U62_AUTHOR ",1)[1].strip() for l in lines if "U62_AUTHOR "in l)
        if "forge"==o.platform:row["registeredOre"]=next(l.split("U62_REGISTRY ",1)[1].strip() for l in lines if "U62_REGISTRY "in l)
        row["xp"]=next(l.split("U62_OBSERVED ",1)[1].strip() for l in lines if "U62_OBSERVED "in l)
        if host!="official":row["fabric"]=next(l.split("U62_FABRIC ",1)[1].strip()for l in lines if "U62_FABRIC "in l)
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
    print(result["hosts"])
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("engine","sdk","cache","eula","out","reference"):p.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--author",action="append",type=Path,default=[]);p.add_argument("--platform",choices=("forge","neo"),required=True)
    run(p.parse_args())
