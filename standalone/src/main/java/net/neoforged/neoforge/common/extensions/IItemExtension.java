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
    default ItemStackTemplate getCraftingRemainder(ItemInstance instance) {
        return ((Item)this).getCraftingRemainder();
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
