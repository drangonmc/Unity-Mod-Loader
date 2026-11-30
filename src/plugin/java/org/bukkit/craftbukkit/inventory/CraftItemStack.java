package org.bukkit.craftbukkit.inventory;

import mc.unity.plugins.BlockViews;
import net.minecraft.world.item.ItemStack;

/** Stack conversions used by plugins exchanging native data components with Paper. */
public final class CraftItemStack extends BlockViews.Stack {
    private CraftItemStack(ItemStack stack) {
        super(stack == null ? ItemStack.EMPTY : stack, () -> {});
    }
    public static ItemStack asNMSCopy(org.bukkit.inventory.ItemStack stack) {
        return nativeCopy(stack);
    }
    public static CraftItemStack asCraftMirror(ItemStack stack) {
        return new CraftItemStack(stack);
    }
    public static org.bukkit.inventory.ItemStack asBukkitMirror(ItemStack stack) {
        return asCraftMirror(stack);
    }
    public static org.bukkit.inventory.ItemStack asBukkitCopy(ItemStack stack) {
        return asCraftMirror(stack == null ? ItemStack.EMPTY : stack.copy());
    }
}
