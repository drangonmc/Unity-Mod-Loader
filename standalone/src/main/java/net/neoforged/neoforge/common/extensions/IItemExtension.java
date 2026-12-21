/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common.extensions;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import java.util.Optional;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;

public interface IItemExtension extends mc.unity.adapter.common.Mining.MiningItem {
    default boolean isDamageable(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
    }
    default boolean isDamaged(ItemStack stack) {
        return stack.getDamageValue() > 0;
    }
    default int getMaxDamage(ItemStack stack) {
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 0);
    }
    default int getDamage(ItemStack stack) {
        return net.minecraft.util.Mth.clamp(stack.getOrDefault(net.minecraft.core.component.DataComponents.DAMAGE, 0), 0, stack.getMaxDamage());
    }
    default void setDamage(ItemStack stack, int damage) {
        stack.set(net.minecraft.core.component.DataComponents.DAMAGE, net.minecraft.util.Mth.clamp(damage, 0, stack.getMaxDamage()));
    }
    default float getXpRepairRatio(ItemStack stack) { return 1.0F; }
    default ItemStackTemplate getCraftingRemainder(ItemInstance instance) {
        return ((Item)this).getCraftingRemainder();
    }
    default boolean canFitInsideContainerItems(ItemStack stack) {
        return ((Item)this).canFitInsideContainerItems();
    }
    default boolean canEquip(ItemStack stack, EquipmentSlot armorType, LivingEntity entity) {
        return entity.isEquippableInSlot(stack, armorType);
    }
    default boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        if (stack.getItem() == Items.BOOK) {
            return true;
        }
        Optional<HolderSet<Item>> primaryItems = enchantment.value().definition().primaryItems();
        return supportsEnchantment(stack, enchantment) && (primaryItems.isEmpty() || stack.is(primaryItems.get()));
    }

    default boolean supportsEnchantment(ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment){
        return mc.unity.adapter.common.SurfaceQueries.supportsDefault(stack,enchantment);
    }
    default String getCreatorModId(net.minecraft.core.HolderLookup.Provider registries,ItemStack stack){return net.neoforged.neoforge.common.CommonHooks.getDefaultCreatorModId(registries,stack);}

    default <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack,int amount,T entity,java.util.function.Consumer<net.minecraft.world.item.Item> onBroken){return amount;}
    default int getBurnTime(ItemStack stack, RecipeType<?> recipe, FuelValues fuels) {
        return ((mc.unity.adapter.forge.ForgeFuel.Values)fuels).burnDuration(stack,recipe);
    }

    default boolean canPerformAction(net.minecraft.world.item.ItemStack stack,net.neoforged.neoforge.common.ItemAbility action) {
        return mc.unity.adapter.neoforge.ToolAbilities.test(stack,action);
    }
}
