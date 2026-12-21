package mc.unity.adapter.common;

import mc.unity.core.Extensions;
import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.extensions.*;
import net.neoforged.neoforge.common.extensions.*;

public final class WorldExtensions {
    private WorldExtensions() {}
    public static ItemStackTemplate remainder(ItemStack stack) {
        Item item = stack.getItem();
        if (Mining.neoItem(item))
            return ((IItemExtension)item).getCraftingRemainder((ItemInstance)stack);
        return ((IForgeItem)item).getCraftingRemainder(stack);
    }
    /** Forge asks on the last fuel only. NeoForge observes the original stack before each shrink. */
    public static boolean consumePlatformFuel(NonNullList<ItemStack> slots, ItemStack fuel) {
        var item = fuel.getItem();
        boolean forge = Mining.forgeItem(item), neo = Mining.neoItem(item);
        if (!forge && !neo && mc.unity.adapter.fabric.LoaderView.upstream())
            return false;
        boolean last = fuel.getCount() == 1;
        ItemStackTemplate remainder =
            (!forge || last) ? ((IForgeItemStack)(Object)fuel).getCraftingRemainder() : null;
        if (forge && last)
            slots.set(1, remainder == null ? ItemStack.EMPTY : remainder.create());
        fuel.shrink(1);
        if (!forge && fuel.isEmpty())
            slots.set(1, remainder == null ? ItemStack.EMPTY : remainder.create());
        return true;
    }
    public static ItemStackTemplate redirectedRemainder(ItemStackTemplate original, ItemStack stack) {
        return mc.unity.adapter.fabric.LoaderView.upstream() ? original : recipeRemainder(original, stack);
    }
    public static ItemStackTemplate recipeRemainder(ItemStackTemplate original, ItemStack stack) {
        return ((IForgeItemStack)(Object)stack).getCraftingRemainder();
    }
    public static boolean bookFallback(boolean book) {
        return book && !mc.unity.runtime.Platforms.hasNeoMods();
    }
    public static boolean primary(boolean original, ItemStack stack, Holder<Enchantment> holder) {
        if (!Mining.neoItem(stack.getItem()) && !mc.unity.runtime.Platforms.hasNeoMods())
            return original;
        if (Mining.ownerOf(stack.getItem().getClass()) == mc.unity.adapter.Entry.Kind.FABRIC)
            return original;
        return ((IItemStackExtension)(Object)stack).isPrimaryItemFor(holder);
    }
    public static boolean equip(LivingEntity target, ItemStack stack, EquipmentSlot slot) {
        if (Mining.forgeItem(stack.getItem()))
            return ((IForgeItemStack)(Object)stack).canEquip(slot, (Entity)target);
        return ((IItemStackExtension)(Object)stack).canEquip(slot, target);
    }
    public static float friction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
        return ((Extensions.StateBehavior)state).getFriction(level, pos, entity);
    }
    public static float power(BlockState state, LevelReader level, BlockPos pos) {
        return ((Mining.MiningState)state).getEnchantPowerBonus(level, pos);
    }
    public static float provided(BlockState state, BlockGetter level, BlockPos pos) {
        if (!Mining.forgeBlock(state) &&
            Mining.ownerOf(state.getBlock().getClass()) != mc.unity.adapter.Entry.Kind.NEOFORGE)
            return 1;
        if (level instanceof LevelReader reader)
            return power(state, reader, pos);
        return ((IBlockExtension)state.getBlock()).getEnchantPowerBonus(state, level, pos);
    }
    public static boolean provider(boolean original, BlockState state, Level world, BlockPos table,
                                   BlockPos offset) {
        if (mc.unity.adapter.fabric.LoaderView.upstream() &&
            Mining.ownerOf(state.getBlock().getClass()) == mc.unity.adapter.Entry.Kind.FABRIC)
            return original;
        return power(state, world, table.offset(offset)) != 0;
    }
    public static int addPower(int bits, Level world, BlockPos table, BlockPos offset) {
        var at = table.offset(offset);
        if (mc.unity.adapter.fabric.LoaderView.upstream()) {
            var owner = Mining.ownerOf(world.getBlockState(at).getBlock().getClass());
            int count = bits + 1;
            return owner == mc.unity.adapter.Entry.Kind.FORGE || owner == mc.unity.adapter.Entry.Kind.NEOFORGE
                ? count | Integer.MIN_VALUE
                : count;
        }
        return Float.floatToRawIntBits(Float.intBitsToFloat(bits) +
                                       power(world.getBlockState(at), world, at));
    }
    public static int bookcases(int bits) {
        return mc.unity.adapter.fabric.LoaderView.upstream() ? bits : (int)Float.intBitsToFloat(bits);
    }
    // The full Fabric API supplies the accumulated float; a platform-provided shelf selects FML truncation.
    public static int roundNegativePower(float negative, int count) {
        return count < 0 ? (int)negative : Math.round(negative);
    }
    public static boolean burns(BlockGetter level, BlockPos pos, Direction face) {
        return ((Extensions.StateBehavior)level.getBlockState(pos)).isFlammable(level, pos, face);
    }
    public static int spread(BlockGetter level, BlockPos pos, Direction face) {
        return ((Extensions.StateBehavior)level.getBlockState(pos)).getFireSpreadSpeed(level, pos, face);
    }
    public static boolean dispenserFlammable(BlockState state, Level level, BlockPos pos, Direction facing) {
        return ((Extensions.StateBehavior)state).isFlammable(level, pos, facing.getOpposite());
    }
    public static boolean igniteDispenser(Level level, BlockPos pos, Direction facing) {
        var state = level.getBlockState(pos);
        return ((Mining.MiningState)state).onCaughtFire(level, pos, facing.getOpposite(), null);
    }
    public static boolean removePrimed(Level level, BlockPos pos, boolean moving, BlockState previous) {
        return previous.getBlock() instanceof net.minecraft.world.level.block.TntBlock &&
            level.removeBlock(pos, moving);
    }
    public static boolean lava(LevelReader level, BlockPos pos, Direction face) {
        if (level.isInsideBuildHeight(pos.getY()) && !level.hasChunkAt(pos))
            return false;
        var state = level.getBlockState(pos);
        if (Mining.forgeBlock(state))
            return state.ignitedByLava() && ((Extensions.StateBehavior)state).isFlammable(level, pos, face);
        return ((IBlockStateExtension)state).ignitedByLava(level, pos, face);
    }
}
