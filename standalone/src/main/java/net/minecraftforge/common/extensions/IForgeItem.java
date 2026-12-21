/* Portions copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.common.extensions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
public interface IForgeItem extends mc.unity.adapter.common.Mining.MiningItem {
    default ItemStackTemplate getCraftingRemainder(ItemStack itemStack) {
        return ((Item)this).getCraftingRemainder();
    }
    default boolean canEquip(ItemStack stack, EquipmentSlot armorType, Entity entity) {
        if (entity instanceof LivingEntity living)
            return living.getEquipmentSlotForItem(stack) == armorType;
        return false;
    }

    default String getCreatorModId(net.minecraft.world.item.ItemStack stack){return net.minecraftforge.common.ForgeHooks.getDefaultCreatorModId(stack);}

    default boolean onBlockStartBreak(net.minecraft.world.item.ItemStack stack,net.minecraft.core.BlockPos pos,net.minecraft.world.entity.player.Player player){return false;}
    default int damageItem(net.minecraft.world.item.ItemStack stack,int amount,net.minecraft.server.level.ServerLevel level,net.minecraft.server.level.ServerPlayer player,boolean canBreak,java.util.function.Consumer<net.minecraft.world.item.Item> onBroken){return amount;}
    default int getBurnTime(net.minecraft.world.item.ItemStack stack,net.minecraft.world.item.crafting.RecipeType<?> recipe){return -1;}
    default boolean canPerformAction(net.minecraft.world.item.ItemStack stack,net.minecraftforge.common.ToolAction action) {
        return mc.unity.adapter.neoforge.ToolAbilities.test(stack,action);
    }
}
