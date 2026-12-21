package mc.unity.runtime;

import mc.unity.api.PluginHost;
import mc.unity.core.Actions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.Container;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.WeatherData;

/** Central server-side checks. An absent host preserves the original operation. */
public final class SurvivalHooks {
    static PluginHost host(Level world) {
        return world instanceof ServerLevel server && server.getServer().isSameThread()?ServerHooks.pluginHost():null;
    }
    public static boolean merge(ItemEntity dest,ItemStack into,ItemEntity source,ItemStack from){
        var h=host(dest.level());
        if(h==null)return true;
        return h.itemMerge(source,dest) && !source.isRemoved() && !dest.isRemoved() &&
            dest.getItem()==into && source.getItem()==from && !from.isEmpty() && !into.isEmpty() &&
            ItemStack.isSameItemSameComponents(into,from);
    }
    public static boolean collect(Container hopper,ItemEntity item){
        var h=host(item.level());
        return h==null || h.collectItem(hopper,item) && !item.isRemoved() && !item.getItem().isEmpty() &&
            (!(hopper instanceof net.minecraft.world.level.block.entity.BlockEntity be) || !be.isRemoved());
    }
    private static final ThreadLocal<java.util.Set<Entity>> mounts=ThreadLocal.withInitial(()->
        java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
    public static boolean ride(Entity rider,Entity mount,boolean enter){
        if(mount==null)return true;
        var h=host(rider.level());
        var pending=mounts.get();
        if(!pending.add(rider))return false;
        boolean cancellable=enter || !rider.isRemoved() && !mount.isRemoved() && rider.isAlive() && mount.isAlive();
        try{
            boolean accepted=mc.unity.adapter.common.WorldEvents.mount(rider,mount,enter);
            if(h!=null && (accepted || !cancellable))accepted=h.ride(rider,mount,enter,cancellable);
            return !cancellable || accepted && !mount.isRemoved() && !rider.isRemoved() && rider.level()==mount.level();
        }finally{
            pending.remove(rider);if(pending.isEmpty())mounts.remove();
        }
    }
    public static boolean mount(Entity rider,Entity vehicle){return ride(rider,vehicle,true);}
    public static boolean dismount(Entity rider){return ride(rider,rider.getVehicle(),false);}
    public static boolean swap(ServerPlayer player){
        var h=host(player.level());
        return h!=null && h.swapHands(player);
    }
    public static int durability(ItemStack stack,int next,ServerPlayer player){
        if(player==null)return next;
        var h=host(player.level());
        int old=stack.getDamageValue();
        if(h==null || next<=old)return next;
        int delta=h.durability(player,stack,next-old);
        if(delta<=0 || stack.isEmpty() || stack.getDamageValue()!=old){
            Actions.resync(player);
            return -1;
        }
        return (int)Math.min(Integer.MAX_VALUE,(long)old+delta);
    }
    public static int ignite(Entity raw,int proposed){
        if(proposed<=raw.getRemainingFireTicks() || proposed<=0)return proposed;
        var h=host(raw.level());
        return h==null?proposed:h.ignite(raw,proposed,PhysicalActions.igniter(raw));
    }
    public static ItemStack finish(ItemStack stack,Level world,LivingEntity actor){
        var h=host(world);
        if(h!=null && actor instanceof ServerPlayer player)return h.consume(player,stack,actor.getUsedItemHand());
        return stack.finishUsingItem(world,actor);
    }
    public static void eat(FoodData data,FoodProperties food,LivingEntity actor,ItemStack item){
        var h=host(actor.level());
        if(!(actor instanceof ServerPlayer player) || h==null){data.eat(food);return;}
        int before=data.getFoodLevel();
        int target=h.food(player,Math.clamp(before+food.nutrition(),0,20),item);
        if(data.getFoodLevel()!=before)return;
        if(target>before){
            float scale=food.nutrition()>0 ? (float)(target-before)/food.nutrition():0;
            data.eat(new FoodProperties(target-before,food.saturation()*scale,food.canAlwaysEat()));
        }else if(target<before)data.setFoodLevel(target);
        if(player.connection!=null)player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHealthPacket(
            player.getHealth(),data.getFoodLevel(),data.getSaturationLevel()));
    }
    public static int exhaustion(int proposed,ServerPlayer player){
        var h=host(player.level());
        return h==null?proposed:h.food(player,proposed,null);
    }
    public static boolean decay(boolean decaying,ServerLevel level,BlockPos position){
        if(!decaying)return false;
        var h=host(level);
        var current=level.getBlockState(position);
        return h==null || h.decay(level,position) && level.getBlockState(position)==current;
    }
    private static BlockState changed(Level level,BlockPos pos,BlockState proposed,boolean moisture){
        var h=host(level);
        if(h==null)return proposed;
        var old=level.getBlockState(pos);
        if(old==proposed)return proposed;
        var target=h.environmentalChange((ServerLevel)level,pos.immutable(),proposed,moisture);
        return level.getBlockState(pos)==old?target:null;
    }
    public static boolean moisture(ServerLevel level,BlockPos pos,BlockState proposed,int flags){
        var state=changed(level,pos,proposed,true);
        return state!=null && level.setBlock(pos,state,flags);
    }
    public static boolean melt(Level level,BlockPos pos,BlockState proposed){
        var state=changed(level,pos,proposed,false);
        if(state==null || !level.setBlockAndUpdate(pos,state))return false;
        level.neighborChanged(pos,state.getBlock(),null);
        return true;
    }
    public static boolean evaporate(Level level,BlockPos pos,boolean moving){
        var state=changed(level,pos,Blocks.AIR.defaultBlockState(),false);
        return state!=null && (state.isAir()?level.removeBlock(pos,moving):level.setBlockAndUpdate(pos,state));
    }
    public static boolean rainCommand(MinecraftServer server,boolean rain,boolean thunder){
        var level=server.overworld();var h=host(level);
        if(h==null)return true;
        var weather=level.getWeatherData();
        if(rain!=weather.isRaining() && !h.weather(level,rain,false,"COMMAND"))return false;
        return thunder==weather.isThundering() || h.weather(level,thunder,true,"COMMAND");
    }
    public static void weather(WeatherData data,boolean next,ServerLevel world,boolean thunder,boolean sleep){
        var h=host(world);
        if(h!=null && (thunder?data.isThundering():data.isRaining())!=next &&
            !h.weather(world,next,thunder,sleep?"SLEEP":"NATURAL"))return;
        if(thunder)data.setThundering(next);else data.setRaining(next);
    }
}