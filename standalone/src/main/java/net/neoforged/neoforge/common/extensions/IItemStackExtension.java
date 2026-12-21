/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common.extensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;
import net.neoforged.neoforge.event.EventHooks;

public interface IItemStackExtension extends mc.unity.adapter.common.Mining.MiningStack{
    default float getXpRepairRatio() {
        ItemStack stack = (ItemStack)(Object)this;
        return ((IItemExtension)stack.getItem()).getXpRepairRatio(stack);
    }
    default boolean canFitInsideContainerItems() {
        var stack = (ItemStack)(Object)this;
        return ((IItemExtension)stack.getItem()).canFitInsideContainerItems(stack);
    }
    default boolean canEquip(EquipmentSlot armorType, LivingEntity entity) {
        return ((IItemExtension)((ItemStack)(Object)this).getItem()).canEquip((ItemStack)(Object)this, armorType, entity);
    }
    default boolean isPrimaryItemFor(Holder<Enchantment> enchantment) {
        return ((IItemExtension)((ItemStack)(Object)this).getItem()).isPrimaryItemFor((ItemStack)(Object)this, enchantment);
    }

    default boolean supportsEnchantment(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment){
        var stack=(ItemStack)(Object)this;return ((IItemExtension)stack.getItem()).supportsEnchantment(stack,enchantment);
    }

    default int getBurnTime(RecipeType<?> recipe, FuelValues fuels) {
        ItemStack stack = (ItemStack)(Object)this;
        if (stack.isEmpty()) return 0;
        int duration = ((IItemExtension)stack.getItem()).getBurnTime(stack, recipe, fuels);
        if (duration < 0) throw new IllegalStateException("Negative burn time for " + stack.getItem());
        return EventHooks.getItemBurnTime(stack, duration, recipe, fuels);
    }
    default <T,C>T getCapability(ItemCapability<T,C> cap,C context){return cap.getCapability((ItemStack)(Object)this,context);}
    default <T>T getCapability(ItemCapability<T,Void> cap){return getCapability(cap,null);}
}
