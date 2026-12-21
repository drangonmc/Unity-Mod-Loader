package mc.unity.runtime;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ContainerInput;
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
    private static final ThreadLocal<DropSource> origin=new ThreadLocal<>();
    private static final class DropSource {
        final ServerPlayer player;
        boolean denied;
        DropSource(ServerPlayer player){this.player=player;}
    }
    public static boolean menuDrop(net.minecraft.world.entity.player.Player user,net.minecraft.world.item.ItemStack stack,boolean random,
                                   net.minecraft.world.inventory.AbstractContainerMenu menu,int slot,net.minecraft.world.inventory.ContainerInput input){
        if(!(user instanceof ServerPlayer player) || ServerHooks.pluginHost()==null){
            user.drop(stack,random);return true;
        }
        var previous=origin.get();var source=new DropSource(player);origin.set(source);
        var offered=stack.copy();
        // A close callback returns the menu cursor. Remove the offered stack first to avoid a second refund.
        if(slot<0 && menu.getCarried()==stack)menu.setCarried(ItemStack.EMPTY);
        try {user.drop(stack,random);}finally{if(previous==null)origin.remove();else origin.set(previous);}
        if(!source.denied)return true;
        if(player.containerMenu!=menu){
            refund(player,offered);
            player.containerMenu.sendAllDataToRemote();
            return false;
        }
        if(slot<0 && (input==net.minecraft.world.inventory.ContainerInput.PICKUP || input==net.minecraft.world.inventory.ContainerInput.QUICK_MOVE)){
            var cursor=menu.getCarried();
            if(cursor==stack)menu.setCarried(offered);
            else {
                if(cursor.isEmpty())menu.setCarried(offered);
                else if(net.minecraft.world.item.ItemStack.isSameItemSameComponents(cursor,offered) && cursor.getCount()+offered.getCount()<=cursor.getMaxStackSize())cursor.grow(offered.getCount());
                else refund(player,offered);
            }
        }else if(input==net.minecraft.world.inventory.ContainerInput.THROW && slot>=0 && slot<menu.slots.size()){
            var target=menu.getSlot(slot);var current=target.getItem();
            if(!target.mayPlace(offered))refund(player,offered);
            else if(current.isEmpty())target.setByPlayer(offered);
            else if(net.minecraft.world.item.ItemStack.isSameItemSameComponents(current,offered) && current.getCount()+offered.getCount()<=target.getMaxStackSize(offered)){
                current.grow(offered.getCount());target.setChanged();
            }else refund(player,offered);
        }else refund(player,offered);
        menu.sendAllDataToRemote();
        return false;
    }
    public static final mc.unity.core.Attachments.Key<List<net.minecraft.world.item.ItemStack>> REFUNDS=new mc.unity.core.Attachments.Key<>(){
        public net.minecraft.resources.Identifier id(){return net.minecraft.resources.Identifier.parse("unity:pending_item_returns");}
        public com.mojang.serialization.Codec<List<net.minecraft.world.item.ItemStack>> codec(){return net.minecraft.world.item.ItemStack.CODEC.listOf();}
        public boolean copyOnDeath(){return true;}
    };
    private static final int MAX_RETURNS=36;
    public static boolean blockedDrop(net.minecraft.world.entity.player.Player who,int slot,ContainerInput action){
        if(!(who instanceof ServerPlayer player) || ServerHooks.pluginHost()==null)return false;
        if(action!=null && slot>=0 && action!=ContainerInput.THROW && action!=ContainerInput.SWAP)return false;
        var pending=mc.unity.core.Attachments.find((mc.unity.core.Attachments.Owner)player,REFUNDS);
        if(pending==null || pending.size()<MAX_RETURNS)return false;
        if(player.connection!=null)player.containerMenu.sendAllDataToRemote();
        return true;
    }
    static List<ItemStack> mergeRefund(List<ItemStack> pending,ItemStack offered){
        var remaining=offered.copy();
        var next=pending==null?new ArrayList<ItemStack>():new ArrayList<>(pending);
        for(int index=0;index<next.size() && !remaining.isEmpty();index++){
            var existing=next.get(index);
            if(!ItemStack.isSameItemSameComponents(existing,remaining))continue;
            int count=Math.min(existing.getMaxStackSize()-existing.getCount(),remaining.getCount());
            if(count<=0)continue;
            next.set(index,existing.copyWithCount(existing.getCount()+count));
            remaining.shrink(count);
        }
        while(!remaining.isEmpty() && next.size()<MAX_RETURNS)next.add(remaining.split(Math.max(1,remaining.getMaxStackSize())));
        if(!remaining.isEmpty())throw new IllegalStateException("Player return queue at capacity");
        return List.copyOf(next);
    }

    private static void refund(ServerPlayer player,ItemStack stack){
        var bag=player.getInventory();
        bag.add(stack);
        bag.setChanged();
        if(stack.isEmpty())return;
        var owner=(mc.unity.core.Attachments.Owner)player;
        var pending=mc.unity.core.Attachments.find(owner,REFUNDS);
        mc.unity.core.Attachments.set(owner,REFUNDS,mergeRefund(pending,stack));
    }
    public static void returnPending(ServerPlayer player){
        if(!player.isAlive() || player.isDeadOrDying())return;
        var owner=(mc.unity.core.Attachments.Owner)player;
        var pending=mc.unity.core.Attachments.find(owner,REFUNDS);
        if(pending==null || pending.isEmpty())return;
        var next=new ArrayList<net.minecraft.world.item.ItemStack>();boolean changed=false;
        for(var item:pending){
            var remaining=item.copy();player.getInventory().add(remaining);
            if(remaining.getCount()!=item.getCount())changed=true;
            if(!remaining.isEmpty())next.add(remaining);
        }
        if(changed){
            player.getInventory().setChanged();
            mc.unity.core.Attachments.set(owner,REFUNDS,next.isEmpty()?null:List.copyOf(next));
        }
    }
    public static void deathRefunds(ServerPlayer player,boolean keep){
        if(keep)return;
        var pending=mc.unity.core.Attachments.set((mc.unity.core.Attachments.Owner)player,REFUNDS,null);
        if(pending!=null)for(var stack:pending)player.drop(stack.copy(),true,false);
    }
    public static boolean drop(ItemEntity item,LivingEntity actor){
        var host=ServerHooks.pluginHost();
        if(host==null || !(actor instanceof ServerPlayer player) || player.isDeadOrDying())return true;
        if(item==null)return true;
        var original=item.getItem().copy();
        var source=origin.get();
        origin.remove();
        boolean allowed;
        try{allowed=host.dropItem(player,item);}finally{if(source!=null)origin.set(source);}
        if(allowed)return true;
        if(source!=null && source.player==player){source.denied=true;return false;}
        var bag=player.getInventory();var selected=bag.getSelectedItem();
        if(selected.isEmpty())bag.setItem(bag.getSelectedSlot(),original);
        else if(net.minecraft.world.item.ItemStack.isSameItemSameComponents(selected,original) && selected.getCount()+original.getCount()<=selected.getMaxStackSize())selected.grow(original.getCount());
        else refund(player,original);
        bag.setChanged();
        if(player.connection!=null)player.containerMenu.sendAllDataToRemote();
        return false;
    }
}
