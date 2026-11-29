package net.fabricmc.fabric.api.event.player;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
public interface UseEntityCallback {
    InteractionResult interact(Player player, Level level, InteractionHand hand,net.minecraft.world.entity.Entity target,net.minecraft.world.phys.EntityHitResult hit);
    Event<UseEntityCallback> EVENT =
        new SessionEvent<>(UseEntityCallback.class, callbacks -> (player, level, hand,target,hit) -> {
            for (var cb : callbacks) {
                var result = cb.interact(player, level, hand,target,hit);
                if (result != InteractionResult.PASS)
                    return result;
            }
            return InteractionResult.PASS;
        });
}
