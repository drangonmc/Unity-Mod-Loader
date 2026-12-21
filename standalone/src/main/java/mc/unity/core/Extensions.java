/* Portions copyright Forge Development LLC and NeoForged contributors. SPDX-License-Identifier: LGPL-2.1-only */
package mc.unity.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class Extensions {
    public interface BlockBehavior {
        default float getFriction(BlockState state,LevelReader level,BlockPos pos,net.minecraft.world.entity.Entity entity){return ((Block)this).getFriction();}
        default int getFlammability(BlockState state,BlockGetter level,BlockPos pos,Direction face){
            return ((FireOdds)Blocks.FIRE).unityBurnOdds(state);
        }
        default boolean isFlammable(BlockState state,BlockGetter level,BlockPos pos,Direction face){return ((StateBehavior)state).getFlammability(level,pos,face)>0;}
        default int getFireSpreadSpeed(BlockState state,BlockGetter level,BlockPos pos,Direction face){
            return ((FireOdds)Blocks.FIRE).unityIgniteOdds(state);
        }

        default BlockState rotate(BlockState state,LevelAccessor level,BlockPos pos,net.minecraft.world.level.block.Rotation rotation){return state.rotate(rotation);}
        default int getLightEmission(BlockState state,BlockGetter level,BlockPos pos){return state.getLightEmission();}

        default PushReaction getPistonPushReaction(BlockState state) { return null; }
        default boolean isSlimeBlock(BlockState state) { return state.is(Blocks.SLIME_BLOCK); }
        default boolean isStickyBlock(BlockState state) { return state.is(Blocks.SLIME_BLOCK) || state.is(Blocks.HONEY_BLOCK); }
        default boolean canStickTo(BlockState state, BlockState other) {
            if (state.is(Blocks.HONEY_BLOCK) && other.is(Blocks.SLIME_BLOCK) || state.is(Blocks.SLIME_BLOCK) && other.is(Blocks.HONEY_BLOCK)) return false;
            return ((StateBehavior)state).isStickyBlock() || ((StateBehavior)other).isStickyBlock();
        }
        default boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            if (state.is(Blocks.REDSTONE_WIRE)) return true;
            if (state.is(Blocks.REPEATER)) {
                Direction facing=state.getValue(RepeaterBlock.FACING);
                return facing==direction || facing.getOpposite()==direction;
            }
            if (state.is(Blocks.OBSERVER)) return direction==state.getValue(ObserverBlock.FACING);
            return state.isSignalSource() && direction!=null;
        }
        default boolean getWeakChanges(BlockState state,LevelReader world,BlockPos pos){
            return this instanceof net.minecraft.world.level.block.ComparatorBlock && state.is(Blocks.COMPARATOR);
        }
        default void onNeighborChange(BlockState state,LevelReader world,BlockPos pos,BlockPos neighbor){
            if(this instanceof net.minecraft.world.level.block.ComparatorBlock && pos.getY()==neighbor.getY() && world instanceof Level level)
                level.neighborChanged(state,pos,world.getBlockState(neighbor).getBlock(),null,false);
        }
        default boolean shouldCheckWeakPower(BlockState state, SignalGetter level, BlockPos pos, Direction side) {
            return state.isRedstoneConductor(level,pos);
        }
        default float getExplosionResistance(BlockState state, BlockGetter level, BlockPos position,
                                             Explosion explosion) {
            return ((Block)this).getExplosionResistance();
        }
    }
    public interface ItemBehavior {
        default boolean onDroppedByPlayer(ItemStack stack,Player player){return true;}
        default void onStopUsing(ItemStack stack,net.minecraft.world.entity.LivingEntity holder,int remaining){}
        default InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) { return InteractionResult.PASS; }
        default boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) { return false; }
        default boolean isPiglinCurrency(ItemStack stack) { return stack.is(PiglinAi.BARTERING_ITEM); }
    }
    public interface FireOdds {
        int unityBurnOdds(BlockState state);
        int unityIgniteOdds(BlockState state);
    }
    public interface StateBehavior {
        default float getFriction(LevelReader level,BlockPos pos,net.minecraft.world.entity.Entity entity){return behavior().getFriction(state(),level,pos,entity);}
        default int getFlammability(BlockGetter level,BlockPos pos,Direction face){return behavior().getFlammability(state(),level,pos,face);}
        default boolean isFlammable(BlockGetter level,BlockPos pos,Direction face){return behavior().isFlammable(state(),level,pos,face);}
        default int getFireSpreadSpeed(BlockGetter level,BlockPos pos,Direction face){return behavior().getFireSpreadSpeed(state(),level,pos,face);}

        private BlockState state(){return (BlockState)this;}
        private BlockBehavior behavior(){return (BlockBehavior)state().getBlock();}
        default BlockState rotate(LevelAccessor world,BlockPos pos,net.minecraft.world.level.block.Rotation rotation){return behavior().rotate(state(),world,pos,rotation);}
        default int getLightEmission(BlockGetter level,BlockPos pos){return behavior().getLightEmission(state(),level,pos);}
        default boolean isStickyBlock(){return behavior().isStickyBlock(state());}
        default boolean isSlimeBlock(){return behavior().isSlimeBlock(state());}
        default boolean canStickTo(BlockState other){return behavior().canStickTo(state(),other);}
        default boolean getWeakChanges(LevelReader world,BlockPos pos){return behavior().getWeakChanges(state(),world,pos);}
        default void onNeighborChange(LevelReader world,BlockPos pos,BlockPos neighbor){behavior().onNeighborChange(state(),world,pos,neighbor);}
        default boolean canRedstoneConnectTo(BlockGetter world,BlockPos pos,Direction side){return behavior().canConnectRedstone(state(),world,pos,side);}
        default boolean shouldCheckWeakPower(SignalGetter world,BlockPos pos,Direction side){return behavior().shouldCheckWeakPower(state(),world,pos,side);}
    }
    public interface StackBehavior {
        default boolean doesSneakBypassUse(LevelReader level,BlockPos pos,Player player){
            var stack=(ItemStack)(Object)this;
            return stack.isEmpty() || ((ItemBehavior)stack.getItem()).doesSneakBypassUse(stack,level,pos,player);
        }
        default boolean isPiglinCurrency(){
            var stack=(ItemStack)(Object)this;return ((ItemBehavior)stack.getItem()).isPiglinCurrency(stack);
        }
        default boolean onDroppedByPlayer(Player player){
            var stack=(ItemStack)(Object)this;return ((ItemBehavior)stack.getItem()).onDroppedByPlayer(stack,player);
        }
        default void onStopUsing(net.minecraft.world.entity.LivingEntity holder,int remaining){
            var stack=(ItemStack)(Object)this;((ItemBehavior)stack.getItem()).onStopUsing(stack,holder,remaining);
        }

    }
    public static boolean currency(ItemStack stack) {
        return ((ItemBehavior)stack.getItem()).isPiglinCurrency(stack);
    }
}
