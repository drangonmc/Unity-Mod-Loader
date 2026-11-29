package net.fabricmc.fabric.api.event.lifecycle.v1;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

public final class ServerEntityEvents {
    private ServerEntityEvents(){}
    public interface AllowLoad {boolean onAllowLoad(Entity entity,ServerLevel world,net.minecraft.world.entity.EntitySpawnReason reason,boolean loadedFromDisk);}
    public interface EquipmentChange {void onChange(net.minecraft.world.entity.LivingEntity entity,net.minecraft.world.entity.EquipmentSlot slot,net.minecraft.world.item.ItemStack previous,net.minecraft.world.item.ItemStack current);}
    public static final Event<AllowLoad> ALLOW_LOAD=new SessionEvent<>(AllowLoad.class,callbacks->(entity,level,reason,saved)->{
        for(var listener:callbacks)if(!listener.onAllowLoad(entity,level,reason,saved))return false;
        return true;
    });
    public static final Event<EquipmentChange> EQUIPMENT_CHANGE=new SessionEvent<>(EquipmentChange.class,callbacks->(entity,slot,previous,current)->{
        for(var listener:callbacks)listener.onChange(entity,slot,previous,current);
    });
    public interface Load {void onLoad(Entity entity,ServerLevel world);}
    public interface Unload {void onUnload(Entity entity,ServerLevel world);}
    public static final Event<Load> ENTITY_LOAD=new SessionEvent<>(Load.class,callbacks->(entity,level)->{for(var c:callbacks)c.onLoad(entity,level);});
    public static final Event<Unload> ENTITY_UNLOAD=new SessionEvent<>(Unload.class,callbacks->(entity,level)->{for(var c:callbacks)c.onUnload(entity,level);});
}
