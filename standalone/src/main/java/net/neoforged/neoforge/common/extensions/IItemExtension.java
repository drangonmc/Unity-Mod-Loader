package net.neoforged.neoforge.common.extensions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;

public interface IItemExtension extends mc.unity.adapter.common.Mining.MiningItem {
    default boolean supportsEnchantment(ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment){
        return stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) || enchantment.value().isSupportedItem(stack);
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
