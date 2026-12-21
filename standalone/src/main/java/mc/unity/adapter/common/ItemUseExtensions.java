package mc.unity.adapter.common;

import mc.unity.adapter.Entry;
import mc.unity.core.Actions;
import mc.unity.core.Extensions;
import mc.unity.runtime.Platforms;
import net.minecraft.core.BlockPos;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.phys.BlockHitResult;

public final class ItemUseExtensions {
    public interface StackUse extends Extensions.StackBehavior {
        default InteractionResult onItemUseFirst(UseOnContext context){
            return first((ItemStack)(Object)this,context);
        }
    }
    private record FirstUse(boolean overridden,boolean forgeAdventure){}
    private static final ClassValue<FirstUse> FIRST=new ClassValue<>(){
        protected FirstUse computeValue(Class<?> type){
            try{
                var implementation=type.getMethod("onItemUseFirst",ItemStack.class,UseOnContext.class).getDeclaringClass();
                return new FirstUse(implementation!=Extensions.ItemBehavior.class,Platforms.ownerKind(implementation)==Entry.Kind.FORGE);
            }catch(NoSuchMethodException failure){throw new IllegalStateException("Missing item interaction extension",failure);}
        }
    };

    private static final ClassValue<Boolean> CUSTOM_STACK_USE=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{return type.getMethod("onItemUseFirst",UseOnContext.class).getDeclaringClass()!=StackUse.class;}
            catch(NoSuchMethodException failure){throw new IllegalStateException("Missing stack interaction extension",failure);}
        }
    };
    public static InteractionResult first(ItemStack stack,UseOnContext context){
        var item=stack.getItem();
        var player=context.getPlayer();
        if(player!=null && !player.getAbilities().mayBuild){
            var block=new BlockInWorld(context.getLevel(),context.getClickedPos(),false);
            if(!stack.canPlaceOnBlockInAdventureMode(block) &&
                !(FIRST.get(item.getClass()).forgeAdventure && stack.canBreakBlockInAdventureMode(block)))return InteractionResult.PASS;
        }
        var result=((Extensions.ItemBehavior)item).onItemUseFirst(stack,context);
        if (player != null && result instanceof InteractionResult.Success success && success.wasItemInteraction())
            player.awardStat(Stats.ITEM_USED.get(item));
        return result;
    }

    /** Null continues the original game mode method, including ordinary block and item interaction. */
    public static InteractionResult beforeBlock(Player player,InteractionHand hand,BlockHitResult hit,Actions.Action policy){
        if(policy!=null && (policy.cancelled || policy.itemPolicy<0))return null;
        var stack=player.getItemInHand(hand);
        if(InteractionEvents.phases()){
            var result=InteractionEvents.before(new UseOnContext(player,hand,hit));
            if(result!=null)return result==InteractionResult.PASS?null:result;
        }
        if(!FIRST.get(stack.getItem().getClass()).overridden && !CUSTOM_STACK_USE.get(stack.getClass()))return null;
        var result=((StackUse)(Object)stack).onItemUseFirst(new UseOnContext(player,hand,hit));
        return result==InteractionResult.PASS?null:result;
    }

    public static boolean allowDrop(net.minecraft.server.level.ServerPlayer player,boolean all){
        var stack=player.getInventory().getSelectedItem();
        if(stack.isEmpty() || !((Extensions.StackBehavior)(Object)stack).onDroppedByPlayer(player))return false;
        if(player.isUsingItem() && player.getUsedItemHand()==InteractionHand.MAIN_HAND && (all || stack.getCount()==1))player.stopUsingItem();
        return true;
    }
    public static void stopping(net.minecraft.world.entity.LivingEntity entity){
        var active=entity.getUseItem();
        if(entity.isUsingItem() && !active.isEmpty())
            ((Extensions.StackBehavior)(Object)active).onStopUsing(entity,entity.getUseItemRemainingTicks());
    }
    public static boolean suppressBlock(boolean vanilla,Player player,BlockHitResult hit,Actions.Action policy){
        if(policy!=null && policy.blockPolicy!=0)return policy.blockPolicy<0;
        if(!vanilla)return false;
        BlockPos pos=hit.getBlockPos();
        return !(((Extensions.StackBehavior)(Object)player.getMainHandItem()).doesSneakBypassUse(player.level(),pos,player) &&
                 ((Extensions.StackBehavior)(Object)player.getOffhandItem()).doesSneakBypassUse(player.level(),pos,player));
    }
}
