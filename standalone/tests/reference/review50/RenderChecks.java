package qa.unity50;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.core.particles.ParticleTypes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.*;
final class RenderChecks {
    static boolean chat,particle,boss;
    static volatile boolean models;
    static void install(IEventBus mod){
        mod.addListener(RegisterFluidModelsEvent.class,e->models=true);
        mod.addListener(RegisterParticleProvidersEvent.class,e->e.registerSpecial(ParticleTypes.NOTE,(options,w,x,y,z,vx,vy,vz,random)->{
            if(!particle){particle=true;System.out.println("U50 PARTICLE provider invoked");}
            return new NoRenderParticle(w,x,y,z){};
        }));
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(CustomizeGuiOverlayEvent.Chat.class,e->{if(Minecraft.getInstance().level!=null && !chat){chat=true;
            e.setPosX(e.getPosX()+1);
            var water=net.minecraft.world.level.material.Fluids.WATER;
            var baked=Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(water.defaultFluidState());
            try{
                var tint=(net.neoforged.neoforge.client.fluid.FluidTintSource)baked.getClass().getMethod("fluidTintSource").invoke(baked);
                if(!models || tint.colorAsStack(new net.neoforged.neoforge.fluids.FluidStack(water,1000))!=0xff3f76e4)
                    throw new AssertionError("Water model tint "+tint+" model register "+models);
            }catch(ReflectiveOperationException err){throw new AssertionError(err);}
            System.out.println("U50 WATER baked model ARGB ff3f76e4");System.out.println("U50 CHAT overlay");}});
        bus.addListener(CustomizeGuiOverlayEvent.BossEventProgress.class,e->{if("Unity50Overlay".equals(e.getBossEvent().getName().getString())){
            e.setIncrement(23);e.setCanceled(true);if(!boss){boss=true;System.out.println("U50 BOSS cancelled increment="+e.getIncrement());}
        }});
    }
}
