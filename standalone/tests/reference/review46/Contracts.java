package qa.unity46;

import java.lang.ref.Reference;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.*;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("unity46checks")
public final class Contracts {
    static final ItemAbility WRENCH=ItemAbility.get("unity46checks:wrench");
    static final class Wrench extends Item {
        Wrench(Item.Properties properties){super(properties);}
        public boolean canPerformAction(ItemStack stack,ItemAbility action){return action==WRENCH;}
        public boolean canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction action){return action.name().equals("unity46checks:wrench");}
    }
    private final BlockCapability<BlockEntity,Void> observed=BlockCapability.createVoid(Identifier.parse("unity46checks:entity"),BlockEntity.class);
    private final BlockPos pos=new BlockPos(751,83,112);
    private final BlockPos retired=new BlockPos(750,84,112);
    private final AtomicInteger notifications=new AtomicInteger();
    private boolean watching,imc,pack,forgePack;
    private static boolean recipe(RecipeManager recipes,String name){
        return recipes.byKey(ResourceKey.create(Registries.RECIPE,Identifier.parse("unity46checks:"+name))).isPresent();
    }
    public Contracts(IEventBus bus,ModContainer container){
        var items=DeferredRegister.createItems("unity46checks");
        var wrench=items.registerItem("wrench",Wrench::new);items.register(bus);
        var builder=new ModConfigSpec.Builder();var value=builder.defineInRange("value",41,1,99);
        var spec=builder.build();container.registerConfig(ModConfig.Type.COMMON,spec,"unity46-fixture.toml");
        bus.addListener(RegisterCapabilitiesEvent.class,e->e.registerBlockEntity(observed,BlockEntityTypes.CHEST,(be,ctx)->be));
        bus.addListener(InterModProcessEvent.class,e->{
            var first=e.getIMCStream("first"::equals).toList();var rest=e.getIMCStream().toList();
            imc=first.size()==1 && rest.size()==1 && first.getFirst().senderModId().equals("unity46sender")
                && first.getFirst().messageSupplier().get().equals("A") && rest.getFirst().messageSupplier().get().equals("B") && e.getIMCStream().findAny().isEmpty();
            if(!imc)throw new AssertionError("IMC ordering, sender or consumption");
        });
        bus.addListener(AddPackFindersEvent.class,e->{
            if(e.getPackType()==net.minecraft.server.packs.PackType.SERVER_DATA && !e.isTrusted()){
                e.addRepositorySource(output->pack=true);
                e.addPackFinders(Identifier.parse("unity46checks:extras/pack"),e.getPackType(),net.minecraft.network.chat.Component.literal("Unity 46 contract pack"),
                    net.minecraft.server.packs.repository.PackSource.BUILT_IN,true,net.minecraft.server.packs.repository.Pack.Position.TOP);
            }
        });
        net.minecraftforge.event.AddPackFindersEvent.BUS.addListener(event->{
            if(event.getPackType()==net.minecraft.server.packs.PackType.SERVER_DATA)event.addRepositorySource(out->forgePack=true);
        });
        NeoForge.EVENT_BUS.addListener(BlockEvent.class,base->{
            if(!(base instanceof BlockEvent.NeighborNotifyEvent e))return;
            if(watching && e.getPos().equals(pos)){
                if(e.getNotifiedSides().contains(Direction.WEST) != (notifications.get()==0))throw new AssertionError("neighbor directions");
                notifications.incrementAndGet();
                if(!e.getNotifiedSides().contains(Direction.WEST))e.setCanceled(true);
            }
        });
        if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())Client.install();
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class,e->{
            e.getDispatcher().register(Commands.literal("unity46checks").requires(s->s.getEntity()==null)
                .then(Commands.argument("restart",BoolArgumentType.bool()).executes(ctx->{
                    var world=ctx.getSource().getLevel();boolean restart=BoolArgumentType.getBool(ctx,"restart");
                    if(!imc || !pack || !forgePack || !recipe(world.getServer().getRecipeManager(),"discovered"))throw new AssertionError("Missing lifecycle IMC="+imc+" Neo="+pack+" Forge="+forgePack+" data="+recipe(world.getServer().getRecipeManager(),"discovered"));
                    if(ModList.get().getModFileById("unity46checks")==null || ModList.get().getModFileById("moreberryuses")==null || ModList.get().getModFileById("absent46")!=null)throw new AssertionError("metadata");
                    var iron=new ItemStack(Items.IRON_INGOT);
                    if(!iron.is(net.neoforged.neoforge.common.Tags.Items.INGOTS_IRON) || !iron.is(net.minecraftforge.common.Tags.Items.INGOTS_IRON))throw new AssertionError("common tag");
                    try{
                        var neo=ItemStack.class.getMethod("canPerformAction",ItemAbility.class);
                        var forge=ItemStack.class.getMethod("canPerformAction",net.minecraftforge.common.ToolAction.class);
                        for(Item item:List.of(Items.IRON_SWORD,Items.IRON_PICKAXE,Items.IRON_AXE,Items.IRON_SHOVEL,Items.IRON_HOE)){
                            String name=item==Items.IRON_SWORD?"sword":item==Items.IRON_PICKAXE?"pickaxe":item==Items.IRON_AXE?"axe":item==Items.IRON_SHOVEL?"shovel":"hoe";
                            if(!(boolean)forge.invoke(new ItemStack(item),net.minecraftforge.common.ToolAction.get(name+"_dig")))throw new AssertionError(name);
                        }
                        if(!(boolean)neo.invoke(new ItemStack(Items.IRON_SWORD),ItemAbilities.SWORD_SWEEP) || (boolean)neo.invoke(iron,ItemAbilities.SWORD_SWEEP)
                        || !(boolean)neo.invoke(new ItemStack(wrench.get()),WRENCH) || !(boolean)forge.invoke(new ItemStack(wrench.get()),net.minecraftforge.common.ToolAction.get("unity46checks:wrench")))throw new AssertionError("custom tool dispatch");
                        checkCache(world);
                    }catch(ReflectiveOperationException err){throw new IllegalStateException(err);}
                    if(value.get()!=(restart?73:41))throw new AssertionError("restored config "+value.get());
                    var raw=CommentedConfig.inMemory();raw.set("value","bad");raw.set("stale",true);var corrected=new ArrayList<String>();
                    if(spec.correct(raw,(action,path,old,current)->corrected.add(action+" "+path))!=2 || !spec.isCorrect(raw) || raw.contains("stale"))throw new AssertionError("config corrections "+corrected);
                    value.set(73);value.save();if(value.get()!=73)throw new AssertionError("config write");
                    notifications.set(0);watching=true;
                    try{world.updateNeighborsAt(pos,Blocks.CHEST);world.updateNeighborsAtExceptFromFacing(pos,Blocks.CHEST,Direction.WEST,null);}
                    finally{watching=false;}
                    if(notifications.get()!=2)throw new AssertionError("neighbor deliveries "+notifications);
                    System.out.println("U46 CORE verified config=73 neighbors=2 imc=2 cache=replace/remove tags=iron tools=custom");return 1;
                })));
            e.getDispatcher().register(Commands.literal("unity46clean").requires(s->s.getEntity()==null).executes(ctx->{
                try{if(refs(ctx.getSource().getLevel()).containsKey(retired.asLong())){System.out.println("U46 CACHE pending");return 0;}}
                catch(ReflectiveOperationException err){throw new IllegalStateException(err);}
                System.out.println("U46 CACHE CLEAN");return 1;
            }));
            e.getDispatcher().register(Commands.literal("unity46tags").requires(s->s.getEntity()==null).executes(ctx->{
                var recipes=ctx.getSource().getServer().getRecipeManager();
                for(String key:List.of("biome","damage","enchantment")){
                    if(recipe(recipes,key+"_empty")==recipe(recipes,key+"_filled"))throw new AssertionError("Dynamic tag "+key);
                }
                boolean empty=recipe(recipes,"biome_empty");
                if(recipe(recipes,"damage_empty")!=empty || recipe(recipes,"enchantment_empty")!=empty)throw new AssertionError("Inconsistent tag reload");
                System.out.println("U46 DYNAMIC TAGS empty="+empty);return 1;
            }));
        });
    }
    private static class Client {
        static void install(){NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.lifecycle.ClientLifecycleEvent.class,e->{if(e instanceof net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent)System.out.println("U46 CLIENT STOPPING (parent listener)");});}
    }
    private Map<?,?> refs(ServerLevel level)throws ReflectiveOperationException {
        var cls=Class.forName("mc.unity.adapter.neoforge.CapabilityChanges");
        var field=cls.getDeclaredField("levels");field.setAccessible(true);var holder=((Map<?,?>)field.get(null)).get(level);
        var buckets=CapabilityListenerHolder.class.getDeclaredField("byChunkThenBlock");buckets.setAccessible(true);
        var block=(Map<?,?>)((Map<?,?>)buckets.get(holder)).get(ChunkPos.pack(retired));
        return block==null?Map.of():block;
    }
    private void checkCache(ServerLevel w)throws ReflectiveOperationException {
        var chunk=w.getChunkAt(pos);w.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var old=w.getBlockEntity(pos);var invalid=new AtomicInteger();
        var cache=BlockCapabilityCache.create(observed,w,pos,(Void)null,()->true,invalid::incrementAndGet);
        if(cache.getCapability()!=old)throw new AssertionError("initial block entity");
        var replacement=new ChestBlockEntity(pos,Blocks.CHEST.defaultBlockState());chunk.setBlockEntity(replacement);
        if(invalid.get()!=1 || cache.getCapability()!=replacement)throw new AssertionError("stale replacement");
        chunk.removeBlockEntity(pos);
        if(invalid.get()!=2 || cache.getCapability()==replacement)throw new AssertionError("stale removal");
        var other=BlockCapabilityCache.create(observed,w,retired,(Void)null);
        var set=(Set<?>)refs(w).get(retired.asLong());if(set==null)throw new AssertionError("missing listener bucket");
        for(var ref:set)((Reference<?>)ref).enqueue();
        Reference.reachabilityFence(other);
        w.removeBlock(pos,false);
    }
}

