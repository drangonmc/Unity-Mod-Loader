package net.fabricmc.fabric.api.networking.v1;
import net.fabricmc.fabric.api.event.Event;
import mc.unity.adapter.fabric.SessionEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;

public final class EntityTrackingEvents {
    private EntityTrackingEvents(){}
    public interface StartTracking {void onStartTracking(Entity entity,ServerPlayer player);}
    public interface StopTracking {void onStopTracking(Entity entity,ServerPlayer player);}
    public static final Event<StartTracking> START_TRACKING=new SessionEvent<>(StartTracking.class,list->(entity,viewer)->{
        for(var listener:list)listener.onStartTracking(entity,viewer);
    });
    public static final Event<StopTracking> STOP_TRACKING=new SessionEvent<>(StopTracking.class,list->(entity,viewer)->{
        for(var listener:list)listener.onStopTracking(entity,viewer);
    });
}
