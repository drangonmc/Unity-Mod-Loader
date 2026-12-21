package qa.unity53;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityTickList;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.handler.DefaultPermissionHandler;

@Mod("unity53")
public class Probe {
    static record Mark(int route) implements CustomPacketPayload{
        static final Type<Mark> TYPE=new Type<>(Identifier.parse("unity53:tracking"));
        public Type<Mark> type(){return TYPE;}
    }
    static final class Rider extends Pig {
        int pre,post,rides;
        Rider(Level level){super(EntityTypes.PIG,level);}
        public void rideTick(){rides++;}
    }
    static void check(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    static void riding(Level world) throws Exception{
        var rider=new Rider(world);var mount=new Pig(EntityTypes.PIG,world);
        check(rider.startRiding(mount,true,false),"mount refused");
        var type=world.isClientSide()?Class.forName("net.minecraft.client.multiplayer.ClientLevel"):ServerLevel.class;
        var field=Arrays.stream(type.getDeclaredFields()).filter(f->f.getType()==EntityTickList.class).findFirst().orElseThrow();
        field.setAccessible(true);var list=(EntityTickList)field.get(world);
        var tick=type.getDeclaredMethod("tickPassenger",Entity.class,Entity.class);tick.setAccessible(true);
        int id=1_600_000_000;while(world.getEntity(id)!=null)id++;rider.setId(id);
        list.add(rider);
        try {
            tick.invoke(world,mount,rider);check(rider.pre==1&&rider.post==0&&rider.rides==0,"cancelled rider");
            tick.invoke(world,mount,rider);check(rider.pre==2&&rider.post==1&&rider.rides==1,"allowed rider");
        }finally{list.remove(rider);rider.stopRiding();}
    }
    public Probe(IEventBus bus){
        var setup=new AtomicInteger();
        bus.addListener(FMLDedicatedServerSetupEvent.class,e->e.enqueueWork(setup::incrementAndGet));
        bus.addListener(RegisterPayloadHandlersEvent.class,e->e.registrar("1").playToClient(Mark.TYPE,ByteBufCodecs.VAR_INT.map(Mark::new,Mark::route),
            (v,ctx)->System.out.println("U53 TRACK "+v.route())));
        var game=NeoForge.EVENT_BUS;
        game.addListener(net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent.class,e->{
            try{var ingredient=net.minecraft.world.item.crafting.Ingredient.class;
                e.getBuilder().getClass().getMethod("addRecipe",ingredient,ingredient,net.minecraft.world.item.ItemStack.class).invoke(e.getBuilder(),
                    net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.FLINT),net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.EMERALD),new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
            }catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
        });
        game.addListener(EntityTickEvent.Pre.class,e->{if(e.getEntity() instanceof Rider r)e.setCanceled(++r.pre==1);});
        game.addListener(EntityTickEvent.Post.class,e->{if(e.getEntity() instanceof Rider r)r.post++;});
        game.addListener(RegisterCommandsEvent.class,e->{
            e.getDispatcher().register(Commands.literal("unity53test").requires(s->s.getEntity()==null).executes(c->{
                var w=c.getSource().getLevel();try{riding(w);}catch(Exception err){throw new IllegalStateException(err);}
                check(setup.get()==1,"dedicated lifecycle "+setup);
                try{
                    var cl=Class.forName("dev.architectury.utils.GameInstance");
                    check(cl.getMethod("getServer").invoke(null)==w.getServer(),"Architectury active server");
                }catch(ReflectiveOperationException err){throw new IllegalStateException(err);}
                check(DefaultPermissionHandler.IDENTIFIER.equals(PermissionAPI.getActivePermissionHandler()),"invalid handler fallback");
                check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("architectury"),"Architectury missing");
                var brew=w.potionBrewing();
                var source=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FLINT);var input=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD);
                check(brew.hasMix(source,input) && brew.mix(input,source).is(net.minecraft.world.item.Items.DIAMOND),"custom brewing result");
                try{
                    check(!((List<?>)brew.getClass().getMethod("getRecipes").invoke(brew)).isEmpty(),"custom recipes");
                    var list=net.neoforged.neoforge.transfer.fluid.FluidUtil.getFirstStackContained(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
                    var waterType=list.getFluidType();
                    var lava=new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1000);
                    check(waterType.getViscosity()==1000 && waterType.getViscosity(list)==1000 && lava.getFluidType().getViscosity(lava)==6000,"vanilla fluid viscosity");
                    check(!list.isEmpty() && list.getAmount()==1000 && list.getFluid()==net.minecraft.world.level.material.Fluids.WATER,"fluid item");
                }catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
                System.out.println("U53 SERVER ride=2/1/1 dedicated=1 defaultPermission=true architectury=true");return 1;
            }));
            e.getDispatcher().register(Commands.literal("unity53peers").requires(s->s.getEntity()==null).executes(c->{
                var w=c.getSource().getLevel();var p=w.getServer().getPlayerList().getPlayerByName("VolumeA");
                System.out.println("U53 PEERS "+w.getChunkSource().chunkMap.getPlayers(p.chunkPosition(),false).stream().map(ServerPlayer::getPlainTextName).sorted().toList());return 1;}));
            e.getDispatcher().register(Commands.literal("unity53tracking").requires(s->s.getEntity()==null).executes(c->{
                var w=c.getSource().getLevel();var p=w.getServer().getPlayerList().getPlayerByName("VolumeA");
                var pos=p.chunkPosition();var recipients=w.getChunkSource().chunkMap.getPlayers(pos,false);
                if(!recipients.contains(p))return 0;
                PacketDistributor.sendToPlayersTrackingChunk(w,pos,new Mark(1),new Mark(2));
                PacketDistributor.sendToPlayersTrackingEntity(p,new Mark(3));
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,new Mark(4));
                System.out.println("U53 SENT chunk="+recipients.stream().map(ServerPlayer::getPlainTextName).sorted().toList());return 1;
            }));
        });
        if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())ClientProbe.install();
    }
}
