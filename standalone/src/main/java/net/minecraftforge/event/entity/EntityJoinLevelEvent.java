package net.minecraftforge.event.entity;
import mc.unity.adapter.forge.CancelBus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
public record EntityJoinLevelEvent(Entity getEntity,Level getLevel,boolean loadedFromDisk) implements EntityEvent,RecordEvent,Cancellable {
    public static final CancellableEventBus<EntityJoinLevelEvent> BUS=new CancelBus<>(EntityJoinLevelEvent.class);
    public EntityJoinLevelEvent(Entity entity,Level level){this(entity,level,false);}
}
