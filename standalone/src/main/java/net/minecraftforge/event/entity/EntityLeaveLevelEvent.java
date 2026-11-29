package net.minecraftforge.event.entity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
public record EntityLeaveLevelEvent(Entity getEntity,Level getLevel) implements EntityEvent,net.minecraftforge.eventbus.api.event.RecordEvent {
    public static final net.minecraftforge.eventbus.api.bus.EventBus<EntityLeaveLevelEvent> BUS=new mc.unity.adapter.forge.CommandBus<>();
}
