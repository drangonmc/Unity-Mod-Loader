package net.fabricmc.fabric.api.event.player;

import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

@FunctionalInterface
public interface AttackEntityCallback {
    InteractionResult interact(Player player, Level level, InteractionHand hand, Entity entity, EntityHitResult hit);

    Event<AttackEntityCallback> EVENT = new SessionEvent<>(AttackEntityCallback.class,
        callbacks -> (player, level, hand, entity, hit) -> {
            for (var callback : callbacks) {
                var result = callback.interact(player, level, hand, entity, hit);
                if (result != InteractionResult.PASS) return result;
            }
            return InteractionResult.PASS;
        });
}
