package qa.unity34;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import java.util.HashSet;
import java.util.Set;

public class FabricChunks implements ModInitializer {
    private final Set<String> seen=new HashSet<>();
    private void mark(String s){if(seen.add(s))System.out.println("U34 FABRIC "+s);}
    public void onInitialize(){
        net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register((target,viewer)->{if(target instanceof net.minecraft.server.level.ServerPlayer p)System.out.println("U40 FABRIC start "+viewer.getGameProfile().name()+" "+p.getGameProfile().name());});
        net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.STOP_TRACKING.register((target,viewer)->{if(target instanceof net.minecraft.server.level.ServerPlayer p)System.out.println("U40 FABRIC stop "+viewer.getGameProfile().name()+" "+p.getGameProfile().name());});
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ALLOW_LOAD.register((entity,level,reason,saved)->{
            boolean block=entity.getBlockX()==43 && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals("minecraft:snow_golem");
            if(block)mark("veto "+reason);return !block;
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.EQUIPMENT_CHANGE.register((entity,slot,oldStack,next)->{
            if(entity instanceof net.minecraft.server.level.ServerPlayer && slot==net.minecraft.world.entity.EquipmentSlot.HEAD &&
                next.is(net.minecraft.world.item.Items.DIAMOND_HELMET))mark("helmet equipped");
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((e,l)->{if(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("minecraft:cow"))mark("cow load");});
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((e,l)->{if(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("minecraft:cow"))mark("cow unload");});
        ServerChunkEvents.CHUNK_LOAD.register((l,c,f)->mark("load "+f));
        ServerChunkEvents.CHUNK_GENERATE.register((l,c)->mark("generate"));
        ServerChunkEvents.CHUNK_UNLOAD.register((l,c)->mark("unload"));
    }
}
