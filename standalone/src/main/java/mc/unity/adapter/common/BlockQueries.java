package mc.unity.adapter.common;

import mc.unity.core.Extensions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

public final class BlockQueries {
    private static final ClassValue<Boolean> CUSTOM_WIRE=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{
                return type.getMethod("canConnectRedstone",BlockState.class,BlockGetter.class,BlockPos.class,Direction.class)
                    .getDeclaringClass()!=Extensions.BlockBehavior.class;
            }catch(NoSuchMethodException failure){throw new IllegalStateException("Missing redstone extension",failure);}
        }
    };
    public static void firstAnalog(BlockState state,net.minecraft.world.level.Level level,BlockPos at,BlockPos source){
        if(!state.is(net.minecraft.world.level.block.Blocks.COMPARATOR))
            ((Extensions.StateBehavior)state).onNeighborChange(level,at,source);
    }
    private static final ClassValue<Boolean> FORGE_WEAK=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{
                var owner=type.getMethod("getWeakChanges",BlockState.class,net.minecraft.world.level.LevelReader.class,BlockPos.class).getDeclaringClass();
                return mc.unity.runtime.Platforms.ownerKind(owner)==mc.unity.adapter.Entry.Kind.FORGE;
            }catch(NoSuchMethodException failure){throw new IllegalStateException(failure);}
        }
    };
    public static void secondAnalog(BlockState state,net.minecraft.world.level.Level level,BlockPos at,BlockPos source,net.minecraft.world.level.block.Block changed){
        if(state.is(net.minecraft.world.level.block.Blocks.COMPARATOR))return;
        var receiver=(Extensions.StateBehavior)state;
        if(!receiver.getWeakChanges(level,at))return;
        if(FORGE_WEAK.get(state.getBlock().getClass()))receiver.onNeighborChange(level,at,source);
        else level.neighborChanged(state,at,changed,null,false);
    }
    public static void verticalAnalog(net.minecraft.world.level.Level level,BlockPos source,net.minecraft.world.level.block.Block changed){
        for(var direction:Direction.Plane.VERTICAL){
            var at=source.relative(direction);
            if(!level.hasChunkAt(at))continue;
            var state=level.getBlockState(at);
            firstAnalog(state,level,at,source);
            if(state.isRedstoneConductor(level,at)){
                var far=at.relative(direction);
                secondAnalog(level.getBlockState(far),level,far,source,changed);
            }
        }
    }
    public static PushReaction piston(PushReaction fallback,BlockState state){
        var actual=((Extensions.BlockBehavior)state.getBlock()).getPistonPushReaction(state);
        return actual==null?fallback:actual;
    }
    private static final ClassValue<Boolean> CUSTOM_ADHESION=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{
                return type.getMethod("isStickyBlock",BlockState.class).getDeclaringClass()!=Extensions.BlockBehavior.class ||
                    type.getMethod("canStickTo",BlockState.class,BlockState.class).getDeclaringClass()!=Extensions.BlockBehavior.class;
            }catch(NoSuchMethodException failure){throw new IllegalStateException("Missing piston extension",failure);}
        }
    };
    private record StateHooks(boolean sticky,boolean adhesion,boolean wire){}
    private static final ClassValue<StateHooks> STATE_HOOKS=new ClassValue<>(){
        protected StateHooks computeValue(Class<?> type){
            try{
                return new StateHooks(type.getMethod("isStickyBlock").getDeclaringClass()!=Extensions.StateBehavior.class,
                    type.getMethod("canStickTo",BlockState.class).getDeclaringClass()!=Extensions.StateBehavior.class,
                    type.getMethod("canRedstoneConnectTo",BlockGetter.class,BlockPos.class,Direction.class).getDeclaringClass()!=Extensions.StateBehavior.class);
            }catch(NoSuchMethodException failure){throw new IllegalStateException("Missing block state extension",failure);}
        }
    };
    private static boolean customAdhesion(BlockState state){
        var hooks=STATE_HOOKS.get(state.getClass());
        return hooks.adhesion || hooks.sticky || CUSTOM_ADHESION.get(state.getBlock().getClass());
    }
    public static boolean sticky(boolean vanilla,BlockState state){
        return customAdhesion(state)?((Extensions.StateBehavior)state).isStickyBlock():vanilla;
    }
    public static boolean adhere(boolean vanilla,BlockState a,BlockState b){
        if(!customAdhesion(a) && !customAdhesion(b))return vanilla;
        return ((Extensions.StateBehavior)a).canStickTo(b) && ((Extensions.StateBehavior)b).canStickTo(a);
    }
    public static boolean wire(boolean vanilla,BlockState state,BlockGetter level,BlockPos pos,Direction direction){
        return CUSTOM_WIRE.get(state.getBlock().getClass()) || STATE_HOOKS.get(state.getClass()).wire?((Extensions.StateBehavior)state).canRedstoneConnectTo(level,pos,direction):vanilla;
    }
}
