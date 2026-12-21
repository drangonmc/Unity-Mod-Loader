/* Portions copyright Forge Development LLC and NeoForged contributors. SPDX-License-Identifier: LGPL-2.1-only */
package mc.unity.adapter.common;

import mc.unity.adapter.Entry;
import mc.unity.core.Extensions;
import mc.unity.runtime.Platforms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;

public final class Mining {
    private Mining() {}

    public interface MiningBlock extends Extensions.BlockBehavior {
        default void onBlockStateChange(net.minecraft.world.level.LevelReader world, BlockPos pos, BlockState oldState, BlockState newState) {}
        default boolean onCaughtFire(BlockState state,Level level,BlockPos pos,net.minecraft.core.Direction face,net.minecraft.world.entity.LivingEntity igniter){
            return !forgeBlock(state);
        }

        default boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
            return EventHooks.doPlayerHarvestCheck(player, state, level, pos);
        }
        default boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
            return state.getBlock().dropFromExplosion(explosion);
        }
    }
    public interface MiningState extends Extensions.StateBehavior {
        default void onBlockStateChange(net.minecraft.world.level.LevelReader world, BlockPos pos, BlockState oldState) {
            var self=(BlockState)(Object)this;
            ((MiningBlock)self.getBlock()).onBlockStateChange(world,pos,oldState,self);
        }
        default boolean onCaughtFire(Level level,BlockPos pos,net.minecraft.core.Direction face,net.minecraft.world.entity.LivingEntity igniter){
            BlockState state=(BlockState)this;
            return ((MiningBlock)state.getBlock()).onCaughtFire(state,level,pos,face,igniter);
        }
        default float getEnchantPowerBonus(net.minecraft.world.level.LevelReader level,BlockPos pos){
            BlockState state=(BlockState)this;
            if (forgeBlock(state)) return ((net.minecraftforge.common.extensions.IForgeBlock)state.getBlock()).getEnchantPowerBonus(state,level,pos);
            return ((net.neoforged.neoforge.common.extensions.IBlockExtension)state.getBlock()).getEnchantPowerBonus(state,level,pos);
        }
        default boolean canHarvestBlock(BlockGetter level, BlockPos pos, Player player) {
            BlockState state = (BlockState)this;
            return ((MiningBlock)state.getBlock()).canHarvestBlock(state, level, pos, player);
        }
        default boolean canDropFromExplosion(BlockGetter level, BlockPos pos, Explosion explosion) {
            BlockState state = (BlockState)this;
            return ((MiningBlock)state.getBlock()).canDropFromExplosion(state, level, pos, explosion);
        }
    }

    private static final ClassValue<java.util.Optional<Entry.Kind>> AUTHOR_PLATFORM = new ClassValue<>() {
        @Override protected java.util.Optional<Entry.Kind> computeValue(Class<?> type) {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                var owner = Platforms.ownerKind(current);
                if (owner != null) return java.util.Optional.of(owner);
            }
            return java.util.Optional.empty();
        }
    };
    public interface MiningItem extends Extensions.ItemBehavior {
        default boolean shouldCauseBlockBreakReset(ItemStack previous, ItemStack selected) {
            if (!selected.is(previous.getItem())) return true;
            var owner=AUTHOR_PLATFORM.get(previous.getItem().getClass());
            if (owner.orElse(Platforms.hasNeoMods() ? Entry.Kind.NEOFORGE : Entry.Kind.FORGE) == Entry.Kind.FORGE || !previous.isDamageableItem() || !selected.isDamageableItem())
                return !ItemStack.isSameItemSameComponents(previous, selected);
            var oldComponents = previous.getComponents();
            var newComponents = selected.getComponents();
            if (oldComponents.isEmpty() || newComponents.isEmpty()) return oldComponents.isEmpty() != newComponents.isEmpty();
            int oldSize = oldComponents.size() - (oldComponents.has(DataComponents.DAMAGE) ? 1 : 0);
            int newSize = newComponents.size() - (newComponents.has(DataComponents.DAMAGE) ? 1 : 0);
            if (oldSize != newSize) return true;
            for (var key : oldComponents.keySet())
                if (key != DataComponents.DAMAGE && !java.util.Objects.equals(oldComponents.get(key),newComponents.get(key))) return true;
            return false;
        }
    }
    public interface MiningStack extends ItemUseExtensions.StackUse {
        default boolean shouldCauseBlockBreakReset(ItemStack selected) {
            ItemStack previous = (ItemStack)(Object)this;
            return ((MiningItem)previous.getItem()).shouldCauseBlockBreakReset(previous, selected);
        }
    }
    public static boolean sameMiningItem(boolean vanilla, ItemStack selected, ItemStack previous) {
        var owner=AUTHOR_PLATFORM.get(previous.getItem().getClass());
        if (owner.orElse(null)==Entry.Kind.FABRIC || owner.isEmpty() && (vanilla || !Platforms.hasNeoMods())) return vanilla;
        return !((MiningStack)(Object)previous).shouldCauseBlockBreakReset(selected);
    }

    public static boolean toolCheck(boolean vanilla, Player player, BlockState state) {
        return net.minecraftforge.event.ForgeEventFactory.doPlayerHarvestCheck(player,state,vanilla);
    }
    public static boolean restricted(Player player, Level level, BlockPos pos, net.minecraft.world.level.GameType mode) {
        return startingBreak(player,pos) || player.blockActionRestricted(level,pos,mode);
    }
    public static boolean startingBreak(Player player, BlockPos pos) {
        ItemStack stack = player.getMainHandItem();
        // A number of multi-loader items retain old signatures on their NeoForge build.
        return !stack.isEmpty() && AUTHOR_PLATFORM.get(stack.getItem().getClass()).orElse(null)==Entry.Kind.FORGE
            && ((net.minecraftforge.common.extensions.IForgeItemStack)(Object)stack).onBlockStartBreak(pos,player);
    }
    public static final class Harvest {
        private final ItemStack tool;
        private final boolean drops;
        private BlockState removalState;
        private mc.unity.core.Events.BrokenBlock broken;
        public void afterDestroy() {
            if (broken != null) mc.unity.core.Events.BLOCK_BROKEN.post(broken);
        }
        private Harvest(ItemStack tool,boolean drops,BlockState state){this.tool=tool;this.drops=drops;this.removalState=state;}
        public ItemStack tool(){return tool;}
        public boolean drops(){return drops;}
        public BlockState removalState(){return removalState;}
    }

    public static Harvest prepare(Player player, BlockState state, Level level, BlockPos pos) {
        ItemStack held=player.getMainHandItem();
        ItemStack original=held.copy();
        if (player.preventsBlockDrops()) return new Harvest(original,false,state);
        boolean drops=((MiningState)state).canHarvestBlock(level,pos,player);
        held.mineBlock(level,state,pos,player);
        return new Harvest(original,drops,state);
    }
    public static mc.unity.adapter.Entry.Kind ownerOf(Class<?> type){ return AUTHOR_PLATFORM.get(type).orElse(null); }
    public static boolean neoItem(net.minecraft.world.item.Item item){
        return AUTHOR_PLATFORM.get(item.getClass()).map(owner->owner==Entry.Kind.NEOFORGE).orElse(!Platforms.hasForgeMods() && Platforms.hasNeoMods());
    }
    public static boolean forgeItem(net.minecraft.world.item.Item item){
        return AUTHOR_PLATFORM.get(item.getClass()).map(owner->owner==Entry.Kind.FORGE).orElse(Platforms.hasForgeMods() && !Platforms.hasNeoMods());
    }
    public static boolean forgeBlock(BlockState state){
        var owner=AUTHOR_PLATFORM.get(state.getBlock().getClass());
        return owner.isPresent() ? owner.get()==Entry.Kind.FORGE : Platforms.hasForgeMods() && (!Platforms.hasNeoMods() || Platforms.isForgeRegistration(state.getBlock()));
    }
    /** Called after transforming third-party mixins so their pre-break cancellation remains ahead of removal. */
    public static BlockState willDestroy(net.minecraft.world.level.block.Block block, Level level, BlockPos pos, BlockState state, Player player){
        return forgeBlock(state) ? state : block.playerWillDestroy(level,pos,state,player);
    }
    public static boolean removeClient(BlockState state, Level level, BlockPos pos, Player player, ItemStack tool, boolean harvest, net.minecraft.world.level.material.FluidState fluid){
        if (forgeBlock(state))
            return ((net.minecraftforge.common.extensions.IForgeBlockState)state).onDestroyedByPlayer(level,pos,player,harvest,fluid);
        return ((net.neoforged.neoforge.common.extensions.IBlockStateExtension)state).onDestroyedByPlayer(level,pos,player,tool,harvest,fluid);
    }
    public static boolean remove(BlockState state,Level level,BlockPos pos,Player player,Harvest harvest,mc.unity.core.Actions.Action decision) {
        if (mc.unity.core.Events.BLOCK_BROKEN.listening())
            harvest.broken = new mc.unity.core.Events.BrokenBlock(level, player, pos, state, level.getBlockEntity(pos));
        if (forgeBlock(state)) {
            var current=level.getBlockState(pos);
            harvest.removalState=current;
            boolean removed=((net.minecraftforge.common.extensions.IForgeBlockState)current).onDestroyedByPlayer(level,pos,player,harvest.drops(),level.getFluidState(pos));
            return removed;
        }
        return ((net.neoforged.neoforge.common.extensions.IBlockStateExtension)state).onDestroyedByPlayer(
            level,pos,player,harvest.tool().copy(),harvest.drops(),level.getFluidState(pos));
    }
}
