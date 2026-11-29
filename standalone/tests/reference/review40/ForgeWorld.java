package qa.unity34;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.level.LevelEvent;
@Mod("forge34world")
public class ForgeWorld {
    public ForgeWorld(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext ownerContext){
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(ownerContext.getModBusGroup()).addListener(event->{
            event.enqueueWork(()->{
                if(!net.minecraftforge.fml.ModLoadingContext.get().getActiveNamespace().equals("forge34world"))throw new AssertionError("Common setup owner");
                System.out.println("U40 FORGE deferred common setup");
            });
        });
        net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.BUS.addListener(e->tracking(e.getEntity(),e.getTarget(),"start"));
        net.minecraftforge.event.entity.player.PlayerEvent.StopTracking.BUS.addListener(e->tracking(e.getEntity(),e.getTarget(),"stop"));
        net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.EntityJoinLevelEvent>)e->{
            if(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType()).toString().equals("minecraft:snow_golem") && e.getEntity().getBlockX()==41){
                System.out.println("U40 FORGE veto snow golem");return true;
            }
            return false;
        });
        net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(event->event.getDispatcher().register(net.minecraft.commands.Commands.literal("u40cap").executes(ctx->{cap(ctx.getSource().getLevel());return 1;})));
        net.minecraftforge.event.entity.EntityLeaveLevelEvent.BUS.addListener(e->{if(qaCow(e.getEntity()))System.out.println("U40 FORGE cow left");});
        net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(event->event.getDispatcher().register(net.minecraft.commands.Commands.literal("u40end").executes(ctx->{
            var p=ctx.getSource().getServer().getPlayerList().getPlayerByName("VolumeA");
            var transition=((net.minecraft.world.level.block.EndPortalBlock)net.minecraft.world.level.block.Blocks.END_PORTAL).getPortalDestination(p.level(),p,p.blockPosition());
            if(transition==null || transition.newLevel()!=p.level() || transition.position().x()!=120.5)throw new AssertionError("return redirected");
            System.out.println("U40 END returned to custom End position");return 1;
        })));
        if(net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient())ClientWatch.register();
        LevelEvent.Load.BUS.addListener(e->mark("load",e));
        LevelEvent.Save.BUS.addListener(e->mark("save",e));
        LevelEvent.Unload.BUS.addListener(e->mark("unload",e));
    }
    private static boolean qaCow(net.minecraft.world.entity.Entity e){return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("minecraft:cow");}
    private static void cap(net.minecraft.server.level.ServerLevel world){
        var pos=new net.minecraft.core.BlockPos(42,80,9);
        var token=new net.minecraftforge.common.capabilities.CapabilityToken<net.minecraftforge.items.IItemHandler>(){};
        var type=net.minecraftforge.common.capabilities.CapabilityManager.get(token);
        if(type!=net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER || !type.isRegistered())throw new AssertionError("Capability identity");
        var be=world.getBlockEntity(pos);var handle=((net.minecraftforge.common.capabilities.ICapabilityProvider)(Object)be).getCapability(type,net.minecraft.core.Direction.UP);
        var used=new int[1];var mapped=handle.lazyMap(h->{used[0]++;return h;});
        if(used[0]!=0)throw new AssertionError("Eager lazyMap");
        var slots=mapped.resolve().orElseThrow();if(used[0]!=1)throw new AssertionError("Capability lookup");
        var input=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT,10);
        if(!net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(slots,input,true).isEmpty() || slots.getStackInSlot(0).getCount()!=60 || !slots.getStackInSlot(1).isEmpty())throw new AssertionError("Simulation changed inventory");
        var left=net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(slots,input,false);
        if(!left.isEmpty() || slots.getStackInSlot(0).getCount()!=64 || slots.getStackInSlot(1).getCount()!=6)throw new AssertionError("Incorrect commit");
        System.out.println("U40 CAP committed 64+6");
    }
    private static void tracking(net.minecraft.world.entity.player.Player viewer,net.minecraft.world.entity.Entity target,String phase){
        if(target instanceof net.minecraft.server.level.ServerPlayer player)
            System.out.println("U40 FORGE "+phase+" "+viewer.getName().getString()+" "+player.getGameProfile().name());
    }
    private static void mark(String phase,LevelEvent e){
        if(e.getLevel() instanceof net.minecraft.world.level.Level local && local.isClientSide())System.out.println("U34 CLIENT FORGEWORLD "+phase);
        if(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
            System.out.println("U34 FORGE "+phase+" "+level.dimension().identifier());
    }
}
