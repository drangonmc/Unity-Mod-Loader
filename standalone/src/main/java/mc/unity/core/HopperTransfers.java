package mc.unity.core;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import mc.unity.runtime.ServerHooks;
import mc.unity.adapter.forge.ItemTransfers;

public final class HopperTransfers {
    public record Endpoint(ServerLevel world,BlockPos pos,Container container,BlockEntity entity,ResourceHandler<ItemResource> storage){}
    public interface Clock {
        void unityCooldown(int ticks);
        boolean unityCustomCooldown();
        long unityTransferTick();
    }
    private static ResourceHandler<ItemResource> vanilla(Container inv,Direction face) {
        return face!=null && inv instanceof WorldlyContainer sided ? new WorldlyContainerWrapper(sided,face) : VanillaContainerWrapper.of(inv);
    }
    public static ContainerOrHandler resolve(Container found,Level level,BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,double x,double y,double z,Direction face){
        if(found!=null)return new ContainerOrHandler(found,null);
        var endpoint=Capabilities.Item.BLOCK.getCapability(level,pos,state,null,face);
        if(endpoint!=null)return new ContainerOrHandler(null,endpoint);
        return VanillaInventoryCodeHooks.getEntityContainerOrHandler(level,x,y,z,face);
    }
    public static int pushEndpoint(ContainerOrHandler result,Level level,BlockPos pos,HopperBlockEntity self){
        return move(level,pos.relative(self.getBlockState().getValue(HopperBlock.FACING)),self,result.container(),true,result.itemHandler());
    }
    public static int pullEndpoint(ContainerOrHandler result,Level level,Hopper self){
        var above=BlockPos.containing(self.getLevelX(),self.getLevelY()+1,self.getLevelZ());
        return move(level,above,self,result.container(),false,result.itemHandler());
    }
    private static int move(Level level,BlockPos pos,Hopper hopper,Container found,boolean push){
        return move(level,pos,hopper,found,push,null);
    }
    private static int move(Level level,BlockPos pos,Hopper hopper,Container found,boolean push,ResourceHandler<ItemResource> resolved){
        try {
            return transfer(level,pos,hopper,found,push,resolved);
        } catch (java.util.ConcurrentModificationException conflict) {
            if(conflict.getSuppressed().length!=0)
                System.getLogger(HopperTransfers.class.getName()).log(System.Logger.Level.ERROR,
                    "Hopper transfer compensation failed at "+pos,conflict);
            return 0;
        }
    }
    private static int transfer(Level level,BlockPos pos,Hopper hopper,Container found,boolean push,ResourceHandler<ItemResource> resolved){
        if(!(level instanceof ServerLevel world) || !world.isLoaded(pos))return -1;
        BlockEntity machine=world.getBlockEntity(pos);
        Direction face=push?world.getBlockState(((BlockEntity)hopper).getBlockPos()).getValue(HopperBlock.FACING).getOpposite():Direction.DOWN;
        ResourceHandler<ItemResource> custom=resolved;
        if(custom==null && machine!=null && !(found instanceof CompoundContainer)){
            custom=Capabilities.Item.BLOCK.unityRegistered(level,pos,machine.getBlockState(),machine,face);
            if(custom==null)custom=ItemTransfers.fromForge(machine,face);
        }
        var host=ServerHooks.pluginHost();
        boolean listening=host!=null && host.movesItems();
        if(custom==null && (found==null || !listening))return -1;
        var other=new Endpoint(world,pos,found,machine,custom!=null?custom:vanilla(found,face));
        var selfPos=hopper instanceof BlockEntity be?be.getBlockPos():BlockPos.containing(hopper.getLevelX(),hopper.getLevelY(),hopper.getLevelZ());
        var self=new Endpoint(world,selfPos,hopper,hopper instanceof BlockEntity be?be:null,vanilla(hopper,null));
        var source=push?self:other;var dest=push?other:self;
        boolean empty=dest.container instanceof HopperBlockEntity h && h.isEmpty();
        var from=source.storage;var to=dest.storage;
        int[] accessible = !push && custom==null && found instanceof WorldlyContainer sided
            ? sided.getSlotsForFace(face).clone() : null;
        for(int i=0;i<from.size();i++){
            var value=from.getResource(i);
            if(value.isEmpty())continue;
            if(!push && custom==null && found!=null){
                if (accessible!=null && i>=accessible.length) continue;
                int nativeSlot=accessible==null ? i : accessible[i];
                if (nativeSlot<0 || nativeSlot>=found.getContainerSize()) continue;
                if(!found.canTakeItem(hopper,nativeSlot,found.getItem(nativeSlot)))continue;
            }
            try(var simulation=Transaction.open(Transaction.getCurrentOpenedTransaction())){
                if(from.extract(i,value,1,simulation)!=1 || to.insert(value,1,simulation)!=1)continue;
            }
            var item=value.toStack(1);
            if(listening){
                item=host.moveItem(source,dest,item,push);
                if(item==null || item.isEmpty()){
                    if(hopper instanceof Clock clock)clock.unityCooldown(8);
                    return 0;
                }
            }
            // Listeners may have edited the inventory, removed a machine or replaced the source since inspection.
            if(!current(source) || !current(dest))return 0;
            try(var tx=Transaction.open(Transaction.getCurrentOpenedTransaction())){
                if(from.extract(i,value,1,tx)!=1)continue;
                int inserted=to.insert(ItemResource.of(item),item.getCount(),tx);
                if(inserted!=item.getCount())continue;
                tx.commit();
            }
            if(empty && dest.container instanceof Clock clock && !clock.unityCustomCooldown()){
                int offset=source.container instanceof Clock previous && clock.unityTransferTick()>=previous.unityTransferTick()?1:0;
                clock.unityCooldown(8-offset);
            }
            return 1;
        }
        return 0;
    }
    private static boolean current(Endpoint e){
        if(e.container instanceof net.minecraft.world.entity.Entity cart && cart.isRemoved())return false;
        return e.entity==null || !e.entity.isRemoved() && e.world.getBlockEntity(e.pos)==e.entity;
    }
    public static int push(Container found,Level level,BlockPos pos,HopperBlockEntity hopper){
        return move(level,pos.relative(hopper.getBlockState().getValue(HopperBlock.FACING)),hopper,found,true);
    }
    public static int pull(Container found,Level level,Hopper hopper){
        return pull(found,level,BlockPos.containing(hopper.getLevelX(),hopper.getLevelY()+1,hopper.getLevelZ()),hopper);
    }
    public static int pull(Container found,Level level,BlockPos above,Hopper hopper){return move(level,above,hopper,found,false);}
}
