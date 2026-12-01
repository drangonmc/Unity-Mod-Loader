package qa.unity50;

import java.util.*;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.redstone.*;
import net.minecraft.world.level.storage.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("unity50checks")
public final class WorldChecks {
    static final BlockPos AT=new BlockPos(754,86,122);
    static final List<Direction> calls=new ArrayList<>();
    static int mode=-1,forgeCount,neoCount,menuOpen,menuClose,effectsAdded,effectsRemoved,pickups,tosses,spawned,mined;
    static boolean inspecting;
    static final AtomicInteger reloads=new AtomicInteger();
    static class Probe extends Block {
        Probe(BlockBehaviour.Properties p){super(p);}
        @Override protected void neighborChanged(BlockState s,Level w,BlockPos p,Block b,Orientation o,boolean piston){
            if(mode>=0)for(Direction d:Direction.values())if(AT.relative(d).equals(p))calls.add(d);
        }
    }
    static class Parent extends Pig {
        final Piece piece;
        Parent(Level w){super(EntityTypes.PIG,w);piece=new Piece(this);}
        public boolean isMultipartEntity(){return true;}
        public PartEntity<?>[] getParts(){return new PartEntity<?>[]{piece};}
    }
    static class Piece extends PartEntity<Parent> {
        Piece(Parent p){super(p);}
        protected void defineSynchedData(SynchedEntityData.Builder b){}
        protected void readAdditionalSaveData(ValueInput i){}
        protected void addAdditionalSaveData(ValueOutput o){}
        public boolean hurtServer(ServerLevel w,DamageSource s,float damage){return false;}
    }
    static void check(boolean ok,String info){if(!ok)throw new AssertionError(info);}
    static void neighbors(ServerLevel w,Block probe){
        for(var d:Direction.values())w.setBlock(AT.relative(d),probe.defaultBlockState(),2);
        try{
            for(int i=0;i<6;i++){
                calls.clear();forgeCount=neoCount=0;mode=i;
                if(i==0||i==1)w.updateNeighborsAt(AT,Blocks.STONE);
                else if(i==2||i==3)w.updateNeighborsAt(AT,Blocks.STONE,null);
                else w.updateNeighborsAtExceptFromFacing(AT,Blocks.STONE,Direction.NORTH,null);
                var wanted=new ArrayList<>(Arrays.asList(NeighborUpdater.UPDATE_ORDER));
                if(i==1||i==2||i==4)wanted.clear();
                if(i==3||i==5)wanted.removeAll(List.of(Direction.UP,Direction.WEST));
                if(i>=4)wanted.remove(Direction.NORTH);
                check(forgeCount==1 && neoCount==1 && calls.equals(wanted),"mode "+i+" expected "+wanted+" got "+calls+" events "+forgeCount+"/"+neoCount);
            }
        }finally{
            mode=-1;for(var d:Direction.values())w.removeBlock(AT.relative(d),false);
        }
    }
    static void entities(ServerLevel w,ServerPlayer player){
        var parent=new Parent(w);parent.setPos(AT.getX(),AT.getY(),AT.getZ());parent.piece.setPos(AT.getX()+5,AT.getY(),AT.getZ());
        check(w.addFreshEntity(parent),"parent spawn");
        try{
            var part=parent.piece;var box=part.getBoundingBox();EntityTypeTest<Entity,Piece> type=EntityTypeTest.forClass(Piece.class);
            check(w.getEntityOrPart(part.getId())==part && w.getEntities((Entity)null,box,e->e==part).contains(part) && w.hasEntities(type,box,e->true) && w.getEntities(type,box,e->true).contains(part),"part index");
            inspecting=true;effectsAdded=effectsRemoved=pickups=tosses=spawned=mined=0;
            check(parent.addEffect(new MobEffectInstance(MobEffects.SPEED,30)) && effectsAdded==1,"effect apply");
            check(!parent.removeEffect(MobEffects.SPEED) && parent.hasEffect(MobEffects.SPEED),"effect remove cancellation");
            parent.removeAllEffects();check(parent.hasEffect(MobEffects.SPEED)&&effectsRemoved==2,"remove-all cancellation");
            var drop=new ItemEntity(w,player.getX(),player.getY(),player.getZ(),new ItemStack(Items.STICK,2));
            drop.setNeverPickUp();drop.playerTouch(player);check(drop.getItem().getCount()==2 && pickups==0,"pickup denied");
            drop.setItem(new ItemStack(Items.FLINT,2));int old=player.getInventory().countItem(Items.FLINT);
            drop.playerTouch(player);check(pickups==1 && player.getInventory().countItem(Items.FLINT)==old+2,"pickup forced");
            player.getInventory().clearOrCountMatchingItems(stack->stack.is(Items.FLINT),2,player.inventoryMenu.getCraftSlots());
            check(player.drop(new ItemStack(Items.FEATHER),false)==null && tosses==1,"toss cancellation");
            var mob=EntityTypes.PIG.create(w,e->{},AT,EntitySpawnReason.COMMAND,false,false);
            check(mob!=null && spawned==1 && !w.addFreshEntity(mob),"spawn cancellation");
            Blocks.STONE.defaultBlockState().getDestroyProgress(player,w,AT);check(mined==1,"break target");
            parent.addTag("unity50death");parent.die(w.damageSources().generic());check(!parent.isRemoved(),"cancelled death");
        }finally{
            inspecting=false;parent.discard();
        }
        check(w.getEntityOrPart(parent.piece.getId())==null,"stale part id");
    }
    public WorldChecks(IEventBus bus,ModContainer container){
        var blocks=DeferredRegister.createBlocks("unity50checks");var probe=blocks.registerBlock("probe",Probe::new);blocks.register(bus);
        var a=new ModConfigSpec.Builder();var common=a.comment("Operator comment").defineInRange("value",10,1,99);
        var b=new ModConfigSpec.Builder();var remote=b.comment("Server owned").defineInRange("value",11,1,99);
        container.registerConfig(ModConfig.Type.COMMON,a.build(),"unity50-common.toml");
        container.registerConfig(ModConfig.Type.SERVER,b.build(),"unity50-server.toml");
        bus.addListener(ModConfigEvent.Reloading.class,e->{if(e.getConfig().getType()==ModConfig.Type.COMMON)reloads.incrementAndGet();
            if(e.getConfig().getType()==ModConfig.Type.SERVER)System.out.println("U50 SERVER VALUE "+remote.get());});
        if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())RenderChecks.install(bus);
        var game=NeoForge.EVENT_BUS;
        game.addListener(NeighborNotifyEvent.class,e->{if(mode<0||!e.getPos().equals(AT))return;neoCount++;
            if(mode==1||mode==2||mode==4)e.setCanceled(true);if(mode==3||mode==5)e.getNotifiedSides().remove(Direction.WEST);});
        net.minecraftforge.event.level.BlockEvent.NeighborNotifyEvent.BUS.addListener((java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.NeighborNotifyEvent>)e->{if(mode>=0&&e.getPos().equals(AT)){forgeCount++;if(mode==3||mode==5)e.getNotifiedSides().remove(Direction.UP);}});
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener((java.util.function.Consumer<net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn>)e->{if(inspecting){spawned++;e.setSpawnCancelled(true);}});
        net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed.BUS.addListener((java.util.function.Consumer<net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed>)e->{if(inspecting && e.getPosition().filter(AT::equals).isPresent()){mined++;e.setNewSpeed(2);}});
        game.addListener(MobEffectEvent.Added.class,e->{if(inspecting)effectsAdded++;});
        game.addListener(MobEffectEvent.Remove.class,e->{if(inspecting){effectsRemoved++;e.setCanceled(true);}});
        game.addListener(ItemEntityPickupEvent.Pre.class,e->{if(inspecting)e.setCanPickup(e.getItemEntity().getItem().is(Items.FLINT)?net.minecraft.util.TriState.TRUE:net.minecraft.util.TriState.FALSE);});
        game.addListener(ItemEntityPickupEvent.Post.class,e->{if(inspecting){check(e.getOriginalStack().getCount()==2 && e.getCurrentStack().isEmpty(),"pickup post");pickups++;}});
        game.addListener(ItemTossEvent.class,e->{if(inspecting){tosses++;e.setCanceled(true);}});
        game.addListener(PlayerContainerEvent.Open.class,e->menuOpen++);
        game.addListener(PlayerContainerEvent.Close.class,e->menuClose++);
        game.addListener(RegisterCommandsEvent.class,e->{
            e.getDispatcher().register(Commands.literal("unity50world").requires(s->s.getEntity()==null).executes(c->{
                var w=c.getSource().getLevel();neighbors(w,probe.get());entities(w,w.getServer().getPlayerList().getPlayers().getFirst());
                System.out.println("U50 WORLD six neighbor paths; part tracking, pickup, toss, effects, spawn, mining verified");return 1;}));
            e.getDispatcher().register(Commands.literal("unity50config").requires(s->s.getEntity()==null).executes(c->{System.out.println("U50 CONFIG "+common.get()+" "+remote.get()+" "+reloads.get());return 1;}));
            e.getDispatcher().register(Commands.literal("unity50save").requires(s->s.getEntity()==null).executes(c->{common.set(37);common.save();remote.set(38);remote.save();System.out.println("U50 SAVED");return 1;}));
            e.getDispatcher().register(Commands.literal("unity50menus").requires(s->s.getEntity()==null).executes(c->{check(menuOpen>=2&&menuClose>=2,"menus "+menuOpen+"/"+menuClose);System.out.println("U50 MENUS "+menuOpen+" "+menuClose);return 1;}));
        });
    }
}
