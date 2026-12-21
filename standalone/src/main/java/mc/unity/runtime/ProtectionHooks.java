package mc.unity.runtime;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.*;
import net.minecraft.world.level.block.state.BlockState;

public final class ProtectionHooks {
    private ProtectionHooks(){}
    public static boolean burn(Level level,BlockPos pos,Direction face){
        var host=ServerHooks.pluginHost();return host==null || !(level instanceof ServerLevel world) || host.burn(world,pos,face==null?null:pos.relative(face));
    }
    public static boolean spread(ServerLevel world,BlockPos pos,BlockState state,int flags,BlockPos from){
        var host=ServerHooks.pluginHost();
        if(host!=null && !pos.equals(from)){
            if(!host.ignite(world,pos,from,null,"SPREAD"))return false;
            state=host.spread(world,pos,from,state);
            if(state==null)return false;
        }
        return world.setBlock(pos,state,flags);
    }
    public static boolean lava(ServerLevel world,BlockPos pos,BlockState state,BlockPos from){
        var host=ServerHooks.pluginHost();
        return (host==null || host.ignite(world,pos,from,null,"LAVA")) && world.setBlockAndUpdate(pos,state);
    }
    public static boolean igniteItem(UseOnContext context,BlockPos pos,String cause){
        var host=ServerHooks.pluginHost();return host==null || !(context.getLevel() instanceof ServerLevel w) || host.ignite(w,pos,null,context.getPlayer(),cause);
    }
    public static boolean flow(LevelAccessor level,BlockPos from,Direction direction){
        var host=ServerHooks.pluginHost();return host==null || !(level instanceof ServerLevel world) || host.flow(world,from,direction);
    }
    public static boolean piston(BlockState state,Level level,BlockPos pos,int mode,Direction direction){
        var host=ServerHooks.pluginHost();boolean extend=mode==0;
        if(host==null || !(level instanceof ServerLevel world) || !host.pistonListening(extend))return true;
        List<BlockPos> affected=new ArrayList<>();
        if(extend || state.is(Blocks.STICKY_PISTON) && mode==1){
            var resolver=new PistonStructureResolver(level,pos,direction,extend);
            if(resolver.resolve()){affected.addAll(resolver.getToPush());affected.addAll(resolver.getToDestroy());}
            else if(extend)return true; // Vanilla rejects the impossible movement.
        }
        return host.piston(world,pos,extend?direction:direction.getOpposite(),extend,affected);
    }
    public static boolean change(Entity entity,BlockPos pos,BlockState next){
        var host=ServerHooks.pluginHost();return host==null || !(entity.level() instanceof ServerLevel) || host.changeBlock(entity,pos,next);
    }
    public static boolean hang(BlockAttachedEntity entity,UseOnContext context){
        var host=ServerHooks.pluginHost();return host==null || !(entity.level() instanceof ServerLevel) || host.hangingPlace(entity,context);
    }
    public static boolean removeHanging(BlockAttachedEntity entity,DamageSource source,String reason){
        var host=ServerHooks.pluginHost();if(host==null || !(entity.level() instanceof ServerLevel))return true;
        if(source!=null)reason=source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)?"EXPLOSION":source.getEntity()!=null || source.getDirectEntity()!=null?"ENTITY":"DEFAULT";
        return host.hangingBreak(entity,source,reason);
    }
    public static boolean drop(ItemEntity item,LivingEntity actor){
        var host=ServerHooks.pluginHost();
        if(host==null || !(actor instanceof ServerPlayer player) || player.isDeadOrDying())return true;
        var original=item.getItem().copy();
        if(host.dropItem(player,item))return true;
        var bag=player.getInventory();var selected=bag.getSelectedItem();
        if(selected.isEmpty())bag.setItem(bag.getSelectedSlot(),original);
        else if(net.minecraft.world.item.ItemStack.isSameItemSameComponents(selected,original) && selected.getCount()+original.getCount()<=selected.getMaxStackSize())selected.grow(original.getCount());
        else bag.add(original);
        if(player.connection!=null)player.containerMenu.sendAllDataToRemote();
        return false;
    }
}
