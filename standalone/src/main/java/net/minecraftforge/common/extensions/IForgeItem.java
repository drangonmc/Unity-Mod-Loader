package net.minecraftforge.common.extensions;
public interface IForgeItem extends mc.unity.core.Extensions.ItemBehavior {
    default int damageItem(net.minecraft.world.item.ItemStack stack,int amount,net.minecraft.server.level.ServerLevel level,net.minecraft.server.level.ServerPlayer player,boolean canBreak,java.util.function.Consumer<net.minecraft.world.item.Item> onBroken){return amount;}
    default int getBurnTime(net.minecraft.world.item.ItemStack stack,net.minecraft.world.item.crafting.RecipeType<?> recipe){return -1;}
    default boolean canPerformAction(net.minecraft.world.item.ItemStack stack,net.minecraftforge.common.ToolAction action) {
        return mc.unity.adapter.neoforge.ToolAbilities.test(stack,action);
    }
}
