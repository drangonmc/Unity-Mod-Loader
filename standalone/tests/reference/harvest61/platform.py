"""Execute the same binary on native Forge/NeoForge and the development candidate."""
import argparse,json,os,shutil,subprocess,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
from mining61 import platform as harness
import acceptance

def build(o):
    neo=o.platform=="neo";pkg="net.neoforged.neoforge" if neo else "net.minecraftforge"
    sdk=[o.sdk/n for n in (("neo.jar","neo-loader.jar","neo-bus.jar","dist.jar") if neo else ("forge.jar","fmlcore.jar","fmlloader.jar","javafmllanguage.jar","bus.jar","dist.jar"))]
    cp=os.pathsep.join(map(str,[*sdk,o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]))
    methods=("""public int getExpDrop(BlockState state,LevelAccessor level,BlockPos pos,BlockEntity be,Entity breaker,ItemStack stack){
        callbacks++;check(breaker!=null,"breaker");var ench=breaker.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return 4+EnchantmentHelper.getItemEnchantmentLevel(ench.getOrThrow(Enchantments.FORTUNE),stack);
    }
    public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,ItemStack tool,boolean harvest,FluidState fluid){
        order.add("remove");check(tool.getDamageValue()+1==player.getMainHandItem().getDamageValue(),"pre-wear snapshot");
        return !deny && level.removeBlock(pos,false);
    }""" if neo else """public int getExpDrop(BlockState state,LevelReader level,RandomSource random,BlockPos pos,int fortune,int silk){
        callbacks++;return silk==0?4+fortune:0;
    }
    public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,boolean harvest,FluidState fluid){
        order.add("remove");if(deny)return false;
        playerWillDestroy(level,pos,state,player);return level.setBlock(pos,fluid.createLegacyBlock(),3);
    }""")
    reg=(f'var blocks={pkg}.registries.DeferredRegister.create(Registries.BLOCK,"harvestcheck");'
         'blocks.register("probe",Probe::new);blocks.register("replacement",Replacement::new);blocks.register(BUS);'
         f'var items={pkg}.registries.DeferredRegister.create(Registries.ITEM,"harvestcheck");'
         'items.register("token",ProbeItem::new);items.register(BUS);').replace('BUS','bus' if neo else 'ctx.getModBusGroup()')
    extra=("""check(ext.getAppearance(level,pos,Direction.NORTH,state,pos).is(Blocks.QUARTZ_BLOCK),"appearance");
    var token=new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse("harvestcheck:token")).orElseThrow());
    var item=(net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)token;
    check(item.supportsEnchantment(silk)&&!item.supportsEnchantment(fortune),"enchantment override");
    check(fromAnvil(p,token,silk) && !fromAnvil(p,token,fortune),"anvil does not respect item veto");""" if neo else '')
    tokens={"MOD_ANNOTATION":("net.neoforged" if neo else "net.minecraftforge")+".fml.common.Mod","AUTHOR_ORE":o.ore,
            "CONSTRUCTOR_ARGS":"net.neoforged.bus.api.IEventBus bus" if neo else "net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext ctx",
            "PLATFORM_METHODS":methods,"REGISTERS":reg,"EXTRA_SURFACE":extra,"CREATOR":("((net.neoforged.neoforge.common.extensions.IItemExtension)authorStack.getItem()).getCreatorModId(level.registryAccess(),authorStack)" if neo else "((net.minecraftforge.common.extensions.IForgeItem)authorStack.getItem()).getCreatorModId(authorStack)"),
            "STATE_INTERFACE":pkg+".common.extensions."+("IBlockStateExtension" if neo else "IForgeBlockState"),
            "REGISTER_EVENT":("net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class,e->schedule(e.getServer()));net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class,e->ready());" if neo else "net.minecraftforge.event.server.ServerStartedEvent.BUS.addListener(e->schedule(e.getServer()));net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(e->ready());"),
            "EXPECT_DENY":'List.of("will","remove")' if neo else 'List.of("remove")',
            "EXPECT_ALLOW":'List.of("will","remove")' if neo else 'List.of("remove","will")',"EXPECTED_VETO_XP":"0" if neo else "7"}
    tokens["FORGE_HELPER"]="" if neo else 'net.minecraftforge.common.ForgeHooks.dropXpForBlock(state,level,pos,tool);check(xp(level,pos)==7,"Forge XP helper");'
    tokens["FORGE_ORACLE"]="false" if neo else "true"
    tokens["RAW_FORTUNE"]="ext.getExpDrop(level,pos,null,p,tool)" if neo else "ext.getExpDrop(level,RandomSource.create(seed),pos,3,0)"
    tokens["RAW_SILK"]="ext.getExpDrop(level,pos,null,p,silky)" if neo else "ext.getExpDrop(level,RandomSource.create(seed),pos,0,1)"
    tokens["EXPECT_RAW_SILK"]="silk==raw" if neo else "silk==0"
    tokens["BOOK_CREATOR"]=tokens["CREATOR"].replace("authorStack","book")
    src=o.out/"HarvestContract.java";text=(HERE/"HarvestContract.java.in").read_text("utf8")
    for k in sorted(tokens,key=len,reverse=True):text=text.replace(k,tokens[k])
    src.write_text(text,"utf8");classes=o.out/"classes";classes.mkdir()
    subprocess.run(["javac","--release","25","-proc:none","-cp",cp,"-d",classes,src,HERE/"Policy.java"],check=True)
    jar=o.out/"harvestcheck.jar"
    with zipfile.ZipFile(jar,"w")as z:
        z.writestr(zipfile.ZipInfo("META-INF/"+("neoforge.mods.toml" if neo else "mods.toml")),'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="harvestcheck"\nversion="1"\n')
        z.writestr(zipfile.ZipInfo("pack.mcmeta"),'{"pack":{"description":"Harvest control","min_format":1,"max_format":150}}')
        with zipfile.ZipFile(o.cache/"versions/26.2/server-26.2.jar")as game:
            z.writestr(zipfile.ZipInfo("data/harvestcheck/enchantment/stored.json"),game.read("data/minecraft/enchantment/silk_touch.json"))
        for p in sorted(classes.rglob("*.class")):z.writestr(zipfile.ZipInfo(p.relative_to(classes).as_posix()),p.read_bytes())
    return jar

def run(o):
    o.out.mkdir(parents=True)
    def configure(host,game):
        if o.platform!="neo":return []
        if host=="unity-full":shutil.copy2(o.fabric,game/"mods"/o.fabric.name)
        harness.policy(type("PluginFixture",(),{"out":game,"cache":o.cache})(),game)
        return ["-Dunity.qa.harvestPolicy=true","-Dmc.unity.pluginsDir="+str(game/"plugins")]
    hosts=("official","unity-light","unity-full") if o.platform=="neo" else ("official","unity")
    receipt=harness.pair(o,build(o),"U61HARVEST_RESULT",hosts,configure)
    for name,row in receipt["hosts"].items():
        lines=(o.out/name/"contract.log").read_text("utf8",errors="replace").splitlines()
        row["measurements"]=next(l.split("U61HARVEST_RAW ",1)[1].strip() for l in lines if "U61HARVEST_RAW " in l)
        if name.startswith("unity-"):
            row["cancellation"]=next(l.split("HARVEST_POLICY ",1)[1].strip() for l in lines if "HARVEST_POLICY " in l)
            assert any("MINING61_BUKKIT denied the secondary block in minecraft:the_nether" in line for line in lines)
            assert row["cancellation"].startswith("protected=0/0 fabricVeto=2/0 permitted=2/2")
    (o.out/"result.json").write_text(json.dumps(receipt,indent=2),"utf8")

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("engine","sdk","cache","reference","eula","out","fabric"):p.add_argument("--"+key,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--ore",required=True);p.add_argument("--platform",choices=("forge","neo"),required=True)
    p.add_argument("--author",action="append",type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())
