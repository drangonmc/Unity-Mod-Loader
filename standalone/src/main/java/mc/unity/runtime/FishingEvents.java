package mc.unity.runtime;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

public final class FishingEvents {
    private FishingEvents(){}
    private static int event(FishingHook hook,Entity target,InteractionHand hand,String state,int xp){
        var host=SurvivalHooks.host(hook.level());
        if(host==null || !(hook.getPlayerOwner() instanceof ServerPlayer player))return xp;
        int result=host.fishing(hook,player,target,hand,state,xp);
        if(hook.isRemoved() || target!=null && target.isRemoved())return -1;
        return result;
    }
    public static boolean cast(FishingHook hook,InteractionHand hand){
        if(event(hook,null,hand,"FISHING",0)>=0)return true;
        if(hook.getPlayerOwner() instanceof ServerPlayer player && player.fishing==hook)player.fishing=null;
        return false;
    }
    public static boolean stage(FishingHook hook,String stage){
        return event(hook,null,null,stage,0)>=0;
    }
    private static InteractionHand hand(FishingHook hook,ItemStack rod){
        var player=hook.getPlayerOwner();
        return player!=null && player.getOffhandItem()==rod?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
    }
    public static boolean pulling(FishingHook hook,Entity entity,ItemStack rod){
        return event(hook,entity,hand(hook,rod),"CAUGHT_ENTITY",0)>=0;
    }
    public static boolean reel(FishingHook hook,ItemStack rod,int damage){
        if(!hook.onGround() && damage!=0)return true;
        return event(hook,null,hand(hook,rod),hook.onGround()?"IN_GROUND":"REEL_IN",0)>=0;
    }
    public static int catchItem(ItemEntity item,FishingHook hook,ItemStack rod){
        return event(hook,item,hand(hook,rod),"CAUGHT_FISH",hook.getRandom().nextInt(6)+1);
    }
}
