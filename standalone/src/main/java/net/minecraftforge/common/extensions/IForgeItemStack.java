/* Portions copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.common.extensions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
public interface IForgeItemStack extends mc.unity.adapter.common.Mining.MiningStack {
    default boolean onBlockStartBreak(net.minecraft.core.BlockPos pos,net.minecraft.world.entity.player.Player player){
        ItemStack stack=(ItemStack)(Object)this;
        return !stack.isEmpty() && ((IForgeItem)stack.getItem()).onBlockStartBreak(stack,pos,player);
    }
    default int damageItem(int amount,net.minecraft.server.level.ServerLevel level,net.minecraft.server.level.ServerPlayer player,boolean canBreak,java.util.function.Consumer<net.minecraft.world.item.Item> onBroken){
        var stack=(ItemStack)(Object)this;
        return ((IForgeItem)stack.getItem()).damageItem(stack,amount,level,player,canBreak,onBroken);
    }
    default int getBurnTime(RecipeType<?> recipe){
        var stack=(ItemStack)(Object)this;
        return ((IForgeItem)stack.getItem()).getBurnTime(stack,recipe);
    }
}
