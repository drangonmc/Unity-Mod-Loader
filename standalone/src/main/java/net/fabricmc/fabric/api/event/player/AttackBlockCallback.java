package net.fabricmc.fabric.api.event.player;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
public interface AttackBlockCallback {
    InteractionResult interact(Player player, Level level, InteractionHand hand,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction face);
    Event<AttackBlockCallback> EVENT =
        new SessionEvent<>(AttackBlockCallback.class, callbacks -> (player, level, hand,pos,face) -> {
            for (var cb : callbacks) {
                var result = cb.interact(player, level, hand,pos,face);
                if (result != InteractionResult.PASS)
                    return result;
            }
            return InteractionResult.PASS;
        });
}
