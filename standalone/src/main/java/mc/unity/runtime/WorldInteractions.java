package mc.unity.runtime;

import mc.unity.api.PluginHost;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** The game owns mutation and item consumption. No speculative insertion on the plugin side. */
public final class WorldInteractions {
    private WorldInteractions(){}
    public static float damage(VehicleEntity entity,DamageSource source,float amount){
        var host=SurvivalHooks.host(entity.level());
        if(host==null)return amount;
        float result=host.vehicleDamage(entity,source,amount);
        return entity.isRemoved()?-1:result;
    }
    public static boolean destroy(VehicleEntity entity,DamageSource source){
        var host=SurvivalHooks.host(entity.level());
        if(host==null)return true;
        if(!host.vehicleDestroy(entity,source)){
            if(!entity.isRemoved())entity.setDamage(40.0f);
            return false;
        }
        return !entity.isRemoved();
    }
    public static boolean enter(Entity raw,BlockPos pos,boolean end){
        var host=SurvivalHooks.host(raw.level());
        return host==null || host.portalContact(raw,pos,end) && !raw.isRemoved();
    }
    public static boolean power(Creeper creeper,LightningBolt bolt){
        var host=SurvivalHooks.host(creeper.level());
        return host==null || host.powered(creeper,bolt) && !creeper.isRemoved();
    }
    public static boolean door(Mob mob,BlockPos pos){
        var level=mob.level();
        var host=SurvivalHooks.host(level);
        if(host==null)return true;
        var old=level.getBlockState(pos);
        return host.breakDoor(mob,pos) && !mob.isRemoved() && level.getBlockState(pos)==old;
    }
    public static boolean snow(Level level,BlockPos pos,BlockState state,Entity golem){
        var host=SurvivalHooks.host(level);
        if(host==null)return level.setBlockAndUpdate(pos,state);
        var old=level.getBlockState(pos);
        var next=host.snow(golem,pos,state);
        return next!=null && !golem.isRemoved() && level.getBlockState(pos)==old && level.setBlockAndUpdate(pos,next);
    }
    public static boolean place(Entity raw,UseOnContext context){
        return place(raw,context.getPlayer(),context.getHand(),context.getClickedPos(),context.getClickedFace());
    }
    public static boolean boat(Entity raw,Player player,InteractionHand hand,BlockHitResult hit){
        return place(raw,player,hand,hit.getBlockPos(),hit.getDirection());
    }
    private static boolean place(Entity raw,Player player,InteractionHand hand,BlockPos pos,Direction face){
        var host=SurvivalHooks.host(raw.level());
        if(host==null || player!=null && !(player instanceof ServerPlayer))return true;
        var old=player==null?null:player.getItemInHand(hand);
        boolean accepted=host.entityPlace(raw,(ServerPlayer)player,pos,face,hand);
        return accepted && !raw.isRemoved() && (player==null || player.getItemInHand(hand)==old);
    }
    public static boolean fill(Player player,InteractionHand hand,LivingEntity target,ItemStack filled){
        if(!(player instanceof ServerPlayer server))return true;
        var host=SurvivalHooks.host(server.level());
        if(host==null)return true;
        var before=player.getItemInHand(hand);
        boolean allowed=host.bucketEntity(target,server,hand,filled);
        if(!allowed || !target.isAlive() || player.getItemInHand(hand)!=before){
            server.containerMenu.sendAllDataToRemote();
            return false;
        }
        return true;
    }
    public static float damageBlock(float progress,ServerPlayer player,BlockPos pos,Direction face){
        var host=SurvivalHooks.host(player.level());
        if(host==null)return progress;
        var old=player.level().getBlockState(pos);
        int result=host.blockDamage(player,pos,face,progress>=1);
        if(result<0 || old!=player.level().getBlockState(pos)){
            player.connection.send(new ClientboundBlockUpdatePacket(player.level(),pos));
            return Float.NEGATIVE_INFINITY;
        }
        return result>0?Math.max(1,progress):progress;
    }
    public static int bottle(int amount,ThrownExperienceBottle entity,HitResult hit,ServerLevel level,int effectId,BlockPos pos,int color){
        var host=SurvivalHooks.host(level);
        PluginHost.Bottle result=host==null?new PluginHost.Bottle(amount,true):host.bottle(entity,hit,amount);
        if(result.effect())level.levelEvent(effectId,pos,color);
        return result.xp();
    }
    public static ItemStack arrow(ItemStack stack,Entity arrow,Player player){
        if(!(player instanceof ServerPlayer server))return stack;
        var host=SurvivalHooks.host(server.level());
        if(host==null)return stack;
        var selected=host.arrow(arrow,server,stack);
        return arrow.isRemoved()?ItemStack.EMPTY:selected;
    }
}
