package qa.target54;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.registries.callback.*;

public final class Gameplay60 {
    interface AddOnly extends AddCallback<Item> {}
    static int subfamilyAdds;
    static final class Dual implements AddCallback<Item>, BakeCallback<Item> {
        int adds,bakes;
        public void onAdd(Registry<Item> r,int id,ResourceKey<Item> key,Item value){if(key.equals(CommonChecks.KEY))adds++;}
        public void onBake(Registry<Item> r){bakes++;}
    }
    static final Dual addOnly=new Dual(), bakeOnly=new Dual();
    static net.minecraft.world.entity.LivingEntity expectedActor;
    static int actorQueries;
    static boolean ravagerAllowed;
    static int ravagerQueries, toolBreaks;

    static void registry(Registry<Item> r) throws ReflectiveOperationException{
        var add=Registry.class.getMethod("addCallback",Class.class,RegistryCallback.class);
        add.invoke(r,AddOnly.class,(AddOnly)(reg,id,key,item)->{if(key.equals(CommonChecks.KEY))subfamilyAdds++;});
        add.invoke(r,AddCallback.class,addOnly);
        add.invoke(r,BakeCallback.class,bakeOnly);
        try{
            add.invoke(r,BakeCallback.class,(AddCallback<Item>)(reg,id,k,v)->{});
            throw new AssertionError("accepted a mismatched callback filter");
        }catch(java.lang.reflect.InvocationTargetException e){
            if(!(e.getCause() instanceof IllegalArgumentException))throw e;
        }
    }
    static void baked(Registry<Item> reg){
        if(reg.componentLookup()==null)throw new AssertionError("uninitialized component lookup");
        reg.getTags().forEach(tag->tag.forEach(holder->{
            if(!holder.is(tag.key()))throw new AssertionError("unrefreshed holder tags");
        }));
        reg.get(CommonChecks.KEY).orElseThrow().tags().count();
        System.out.println("U60 BAKE lookup and tags readable");
    }
    static void install(){
        CommerceApis.install();
        var spec=new net.neoforged.neoforge.common.ModConfigSpec.Builder();
        spec.define("active",true);
        var configType=net.neoforged.fml.config.ModConfig.Type.COMMON;
        var mod=net.neoforged.fml.ModList.get().getModContainerById("nativeevents").orElseThrow();
        mod.registerConfig(configType,spec.build(),"gameplay60.toml");
        var files=net.neoforged.fml.config.ModConfigs.getConfigFileNames("nativeevents",configType);
        if(!files.contains("gameplay60.toml") || !net.neoforged.fml.config.ModConfigs.getModConfigs("nativeevents").contains(
                net.neoforged.fml.config.ModConfigs.getFileMap().get("gameplay60.toml")))throw new AssertionError("config file lookup");
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(PlayerDestroyItemEvent.class,e->{
            if(e.getOriginal().is(Items.IRON_PICKAXE)){
                if(e.getHand()!=InteractionHand.MAIN_HAND || e.getOriginal().getDamageValue()!=e.getOriginal().getMaxDamage()-1)
                    throw new AssertionError("lost pre-break hand state");
                toolBreaks++;
            }
        });
        bus.addListener(EntityMobGriefingEvent.class,e->{
            if(expectedActor!=null){if(e.getEntity()!=expectedActor)throw new AssertionError("victim reported as mobGriefing actor");actorQueries++;}
            if(e.getEntity() instanceof Ravager){ravagerQueries++;e.setCanGrief(ravagerAllowed);}
        });
        bus.addListener(CommandEvent.class,e->{
            var parsed=e.getParseResults();
            String cmd=parsed.getReader().getString();
            if(cmd.equals("setblock 12 140 12 stone"))e.setCanceled(true);
            if(cmd.equals("setblock 11 140 12 glass"))e.setException(new IllegalStateException("U61 rejected by listener"));
            if(cmd.equals("setblock 11 140 12 dirt")){
                var source=parsed.getContext().getSource().withPosition(new net.minecraft.world.phys.Vec3(11,140,12)).withSuppressedOutput();
                e.setParseResults(source.getServer().getCommands().getDispatcher().parse("setblock ~ ~ ~ gold_block",source));
            }
            if(cmd.equals("setblock 12 140 12 dirt")){
                var source=parsed.getContext().getSource();
                e.setParseResults(source.getServer().getCommands().getDispatcher().parse("setblock 12 140 12 emerald_block",source));
            }
        });
    }
    static void tagsPopulated() {
        var key=ResourceKey.<String>createRegistryKey(net.minecraft.resources.Identifier.parse("nativeevents:phase"));
        var registry=new MappedRegistry<>(key,com.mojang.serialization.Lifecycle.stable());
        var item=registry.register(ResourceKey.create(key,net.minecraft.resources.Identifier.parse("nativeevents:entry")),"entry",RegistrationInfo.BUILT_IN);
        var tag=net.minecraft.tags.TagKey.create(key,net.minecraft.resources.Identifier.parse("nativeevents:bound"));
        registry.bindTags(Map.of(tag,List.of(item)));
        int[] fired={0};
        try {
            Registry.class.getMethod("addCallback",RegistryCallback.class).invoke(registry,(BakeCallback<String>)r->{
                if(r.componentLookup()==null||r.getTags().count()!=1||!r.get(tag).orElseThrow().contains(item)
                        ||!item.tags().anyMatch(tag::equals))throw new AssertionError("tag and holder not fully bound");
                fired[0]++;
            });
        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
        registry.freeze();registry.freeze();
        if(fired[0]!=1)throw new AssertionError("duplicate or missing bake");
        System.out.println("U60 TAGS nonempty forward and reverse membership; two freezes one callback");
    }
    static void joined(ServerPlayer player){
        tagsPopulated();
        NativeExtensions.verify(player);
        CommerceApis.joined(player);
        BuiltInRegistries.ITEM.freeze();
        if(subfamilyAdds!=1||addOnly.adds!=1||addOnly.bakes!=0||bakeOnly.adds!=0||bakeOnly.bakes!=1)throw new AssertionError("typed callback filtering");
        var world=player.level();
        var pos=player.blockPosition().offset(2,1,0);
        var tool=new ItemStack(Items.IRON_PICKAXE);
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);
        world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        if(!player.gameMode.destroyBlock(pos)||tool.isEmpty()||toolBreaks!=0)throw new AssertionError("ordinary mining");
        tool.setDamageValue(tool.getMaxDamage()-1);
        world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        if(!player.gameMode.destroyBlock(pos)||!tool.isEmpty()||toolBreaks!=1)throw new AssertionError("broken mining tool");
        var mob=new Ravager(EntityTypes.RAVAGER,world);
        world.setBlockAndUpdate(pos.below(),Blocks.FARMLAND.defaultBlockState());
        world.setBlockAndUpdate(pos,Blocks.WHEAT.defaultBlockState());
        for(boolean allow:List.of(false,true)){
            ravagerAllowed=allow;
            world.getBlockState(pos).entityInside(world,pos,mob,InsideBlockEffectApplier.NOOP,true);
            if(world.getBlockState(pos).isAir()!=allow)throw new AssertionError("crop collision "+allow);
        }
        if(ravagerQueries!=2)throw new AssertionError("grief callbacks "+ravagerQueries);
        world.setBlockAndUpdate(pos,Blocks.PITCHER_CROP.defaultBlockState());
        for(boolean allow:List.of(false,true)){
            ravagerAllowed=allow;
            world.getBlockState(pos).entityInside(world,pos,mob,InsideBlockEffectApplier.NOOP,true);
            if(world.getBlockState(pos).isAir()!=allow)throw new AssertionError("pitcher crop did not respect grief callback");
        }
        if(ravagerQueries!=4)throw new AssertionError("pitcher crop callback count");
        var victim=new net.minecraft.world.entity.decoration.ArmorStand(EntityTypes.ARMOR_STAND,world);
        for(String[] row:new String[][]{{"net.minecraft.world.entity.animal.goat.GoatAi","RAM_TARGET_CONDITIONS"},
                                       {"net.minecraft.world.entity.animal.nautilus.NautilusAi","ATTACK_TARGET_CONDITIONS"}}){
            try{
                var field=Class.forName(row[0]).getDeclaredField(row[1]);field.setAccessible(true);
                var conditions=(net.minecraft.world.entity.ai.targeting.TargetingConditions)field.get(null);
                expectedActor=player;
                conditions.test(world,player,victim);
            }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            finally{expectedActor=null;}
        }
        if(actorQueries!=2)throw new AssertionError("AI selectors: "+actorQueries);
        System.out.println("U61 MOB pitcher crop preserved/destroyed; both selectors attributed to attacker");
        var spot=new BlockPos(12,140,12);
        world.getChunkAt(spot);world.setBlockAndUpdate(spot,Blocks.AIR.defaultBlockState());
        var server=world.getServer();var commands=server.getCommands();var source=server.createCommandSourceStack();
        commands.performPrefixedCommand(source,"setblock 12 140 12 stone");
        if(!world.getBlockState(spot).isAir())throw new AssertionError("cancelled command ran");
        commands.performPrefixedCommand(source,"setblock 12 140 12 dirt");
        if(!world.getBlockState(spot).is(Blocks.EMERALD_BLOCK))throw new AssertionError("command was not replaced");
        var replacement=new BlockPos(11,140,12);
        world.setBlockAndUpdate(replacement,Blocks.AIR.defaultBlockState());
        commands.performPrefixedCommand(source,"setblock 11 140 12 glass");
        if(!world.getBlockState(replacement).is(Blocks.GLASS))throw new AssertionError("exception alone must not cancel");
        var originalPos=new BlockPos(10,140,12);
        world.setBlockAndUpdate(originalPos,Blocks.AIR.defaultBlockState());
        commands.performPrefixedCommand(source.withPosition(new net.minecraft.world.phys.Vec3(10,140,12)),"setblock 11 140 12 dirt");
        if(!world.getBlockState(originalPos).is(Blocks.GOLD_BLOCK)||!world.getBlockState(replacement).is(Blocks.GLASS))
            throw new AssertionError("original NeoForge command source semantics changed");
        var archives=net.neoforged.fml.ModList.get().getModFileById("nativeevents").getFile().getContents();
        var classes=new java.util.HashSet<String>();
        archives.visitContent("qa/",(name,resource)->{
            if(name.endsWith(".class"))try(var in=resource.open()){
                if(in.read()!=0xca)throw new AssertionError(name);
                classes.add(name);
            }catch(java.io.IOException failure){throw new AssertionError(failure);}
        });
        if(classes.stream().noneMatch(n->n.endsWith("CommonChecks.class")))throw new AssertionError(classes);
        var versions=net.minecraftforge.fml.loading.FMLLoader.versionInfo();
        if(!versions.mcAndForgeVersion().equals("26.2-65.1.5"))throw new AssertionError(versions);
        System.out.println("U61 ABI original command source, exception-only execution, Forge version, FML resource visitor");
        var ft=new net.minecraftforge.fluids.FluidType(net.minecraftforge.fluids.FluidType.Properties.create().descriptionId("fluid.test")
            .density(1450).viscosity(321).temperature(480).fallDistanceModifier(0.8f).canExtinguish(true)
            .sound(net.minecraftforge.common.SoundActions.BUCKET_FILL,net.minecraft.sounds.SoundEvents.BUCKET_FILL_LAVA));
        if(ft.getDensity()!=1450||ft.getViscosity()!=321||ft.getTemperature()!=480||!ft.canExtinguish(player)||
                ft.getSound(net.minecraftforge.common.SoundActions.BUCKET_FILL)!=net.minecraft.sounds.SoundEvents.BUCKET_FILL_LAVA||
                ft.getFallDistanceModifier(player)!=0.8f)throw new AssertionError("fluid attributes");
        var fluid=new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000);
        if(!fluid.getTranslationKey().equals("block.minecraft.water")||fluid.getDisplayName().getString().isEmpty())throw new AssertionError("fluid stack name");
        var ids=new ArrayList<String>();net.neoforged.fml.ModList.get().forEachModInOrder(c->ids.add(c.getModId()));
        if(!ids.contains("nativeevents") || ids.size()!=new HashSet<>(ids).size())throw new AssertionError("ordered mod containers");
        System.out.println("U60 GAME filtered=1/0,0/1 broken=1 grief=deny,allow command=cancel,replace fluid=1450/321/480 containers="+ids.size());
    }
}
