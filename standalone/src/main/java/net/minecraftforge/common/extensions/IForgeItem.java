package net.minecraftforge.common.extensions;
public interface IForgeItem extends mc.unity.core.Extensions.ItemBehavior {
    default boolean canPerformAction(net.minecraft.world.item.ItemStack stack,net.minecraftforge.common.ToolAction action) {
        return mc.unity.adapter.neoforge.ToolAbilities.test(stack,action);
    }
}
