package mc.unity.adapter.neoforge;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;

public record HandBreak(InteractionHand hand, ItemStack original) {
    public static HandBreak before(ItemStack stack, int newDamage, ServerPlayer player) {
        if (player == null || (!NeoBus.clientEvent(PlayerDestroyItemEvent.class) && !net.minecraftforge.event.entity.player.PlayerDestroyItemEvent.BUS.hasListeners()) ||
                stack.getCount() != 1 || newDamage < stack.getMaxDamage()) return null;
        for (var hand : InteractionHand.values()) {
            if (player.getItemInHand(hand) == stack) return new HandBreak(hand, stack.copy());
        }
        return null;
    }

    public static void after(HandBreak pending, ItemStack stack, ServerPlayer player) {
        if (pending != null && stack.isEmpty()) EventHooks.onPlayerDestroyItem(player, pending.original, pending.hand);
    }
}
