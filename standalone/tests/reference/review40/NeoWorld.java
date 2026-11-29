package qa.unity34;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
@Mod("neo34world")
public class NeoWorld {
    public NeoWorld(){
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking.class,e->{if(e.getTarget() instanceof net.minecraft.server.level.ServerPlayer p)System.out.println("U40 NEO start "+e.getEntity().getName().getString()+" "+p.getGameProfile().name());});
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.StopTracking.class,e->{if(e.getTarget() instanceof net.minecraft.server.level.ServerPlayer p)System.out.println("U40 NEO stop "+e.getEntity().getName().getString()+" "+p.getGameProfile().name());});
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent.class,e->{if(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType()).toString().equals("minecraft:cow"))System.out.println("U40 NEO cow left");});
        NeoForge.EVENT_BUS.addListener(LevelEvent.Load.class,e->mark("load",e));
        NeoForge.EVENT_BUS.addListener(LevelEvent.Save.class,e->mark("save",e));
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class,e->mark("unload",e));
    }
    private static void mark(String phase,LevelEvent e){
        if(e.getLevel() instanceof net.minecraft.world.level.Level local && local.isClientSide())System.out.println("U34 CLIENT NEOWORLD "+phase);
        if(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
            System.out.println("U34 NEO "+phase+" "+level.dimension().identifier());
    }
}
