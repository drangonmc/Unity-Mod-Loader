package qa.release100;

import java.util.ConcurrentModificationException;
import mc.unity.adapter.forge.BulkItemTransfer;
import mc.unity.adapter.forge.GameEvents;
import mc.unity.adapter.forge.PlainItemTransactions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** No capabilities are registered. All item endpoints and upgrades belong to the author JARs. */
public final class TransferMachines extends JavaPlugin {
    private static final ItemResource IRON=ItemResource.of(Items.IRON_INGOT);
    private static final ItemResource SHARDS=ItemResource.of(Items.AMETHYST_SHARD);
    private static final ItemResource GOLD=ItemResource.of(Items.GOLD_INGOT);
    private PlainItemTransactions.Reservation pending;
    private static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    private static BlockEntity tile(ServerLevel level,int x){
        var be=level.getBlockEntity(new BlockPos(x,201,10));
        check(be!=null,"missing block entity x="+x);
        return be;
    }
    private static IItemHandler nativePort(BlockEntity be) {
        var h=((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
        check(!(h instanceof IItemHandlerModifiable),"expected an ordinary Forge port");
        check(h.getClass().getProtectionDomain().getCodeSource().getLocation().equals(
            be.getClass().getProtectionDomain().getCodeSource().getLocation()),"provider origin");
        return h;
    }
    private static ResourceHandler<ItemResource> port(BlockEntity be) {
        return Capabilities.Item.BLOCK.getCapability(be.getLevel(),be.getBlockPos(),be.getBlockState(),be,Direction.WEST);
    }
    private static String contents(IItemHandler h){
        StringBuilder result=new StringBuilder();
        for(int i=0;i<h.getSlots();i++){
            var stack=h.getStackInSlot(i);
            if(!stack.isEmpty())result.append(i).append('=').append(BuiltInRegistries.ITEM.getKey(stack.getItem())).append('*').append(stack.getCount()).append(',');
        }
        return result.toString();
    }
    private static int slot(IItemHandler h,ItemResource target){
        for(int i=0;i<h.getSlots();i++)if(target.matches(h.getStackInSlot(i)))return i;
        throw new AssertionError("missing "+target+" in "+contents(h));
    }
    private static int count(IItemHandler h,ItemResource target){
        int total=0;
        for(int i=0;i<h.getSlots();i++){
            var s=h.getStackInSlot(i);
            if(target.matches(s))total+=s.getCount();
        }
        return total;
    }
    private static void compressed(IItemHandler h,int blocks,int ingots,int nuggets){
        check(count(h,ItemResource.of(Items.IRON_BLOCK))==blocks && count(h,IRON)==ingots &&
            count(h,ItemResource.of(Items.IRON_NUGGET))==nuggets,"wrong compression projections "+contents(h));
    }
    private void compact(ServerLevel world){
        var machine=tile(world,8);
        var direct=nativePort(machine);
        var bridge=port(machine);
        try(var tx=Transaction.openRoot()){
            check(bridge.insert(0,IRON,18,tx)==18,"preview compact insert");
        }
        check(count(direct,IRON)==0,"preview wrote physical inventory");
        try(var tx=Transaction.openRoot()){
            check(bridge.insert(0,IRON,18,tx)==18,"compact insert");
            tx.commit();
        }
        compressed(direct,2,18,162);
        try(var tx=Transaction.openRoot()){
            check(bridge.extract(slot(direct,IRON),IRON,9,tx)==9,"compact extract");
            tx.commit();
        }
        compressed(direct,1,9,81);
        getLogger().info("U71_EDGE compressed initial=2/18/162 final=1/9/81 slots="+contents(direct));
    }
    private static boolean voidActive(BlockEntity be)throws ReflectiveOperationException{
        var attributes=be.getClass().getMethod("getDrawerAttributes");
        return (boolean)attributes.getReturnType().getMethod("isVoid").invoke(attributes.invoke(be));
    }
    private void overflow(ServerLevel level)throws ReflectiveOperationException{
        var machine=tile(level,10);var h=nativePort(machine);
        int cap=h.getSlotLimit(1);
        check(cap>0 && cap<=1000000,"capacity "+cap);
        for(int remaining=cap;remaining>0;remaining-=64)
            check(h.insertItem(0,SHARDS.toStack(Math.min(64,remaining)),false).isEmpty(),"seed capacity");
        check(count(h,SHARDS)==cap && h.insertItem(0,SHARDS.toStack(1),true).getCount()==1,"before upgrade");
        var upgrades=machine.getClass().getMethod("upgrades");
        var upgrade=BuiltInRegistries.ITEM.getValue(Identifier.parse("storagedrawers:void_upgrade"));
        check((boolean)upgrades.getReturnType().getMethod("addUpgrade",ItemStack.class)
            .invoke(upgrades.invoke(machine),new ItemStack(upgrade)),"upgrade rejected");
        check(voidActive(machine),"missing void attribute");
        var connector=tile(level,14);
        var source=port(connector);
        check(source.getClass().getProtectionDomain().getCodeSource().getLocation().equals(
                connector.getClass().getProtectionDomain().getCodeSource().getLocation()),"foreign connector");
        var barrel=(Container)tile(level,15);
        var destination=port(machine);
        check(barrel.getItem(0).getCount()==64 && source.getAmountAsInt(0)==64,"source amount");
        try(var tx=Transaction.openRoot()){
            check(ResourceHandlerUtil.move(source,destination,SHARDS::equals,64,tx)==64,"abort preview");
        }
        check(barrel.getItem(0).getCount()==64 && count(h,SHARDS)==cap,"abort changed stock");
        int moved=ResourceHandlerUtil.move(source,destination,SHARDS::equals,64,null);
        check(moved==64 && barrel.getItem(0).isEmpty() && count(h,SHARDS)==cap,"void settlement");
        barrel.setItem(0,SHARDS.toStack(23));
        try(var reservation=BulkItemTransfer.reserve(machine,Direction.WEST,0,connector,Direction.WEST,0,SHARDS,23,true,null)){
            check(reservation.amount()==23 && reservation.commit()==23,"bulk settlement");
        }
        check(barrel.getItem(0).isEmpty() && count(h,SHARDS)==cap,"bulk source reconciliation");
        getLogger().info("U71_EDGE void capacity="+cap+" before=64 abort=64 accepted=64 bulk=23 source=0");
    }
    private void stage(ServerLevel level){
        var endpoint=tile(level,12);
        var before=count(nativePort(endpoint),GOLD);
        try(var tx=Transaction.openRoot()){
            check(port(endpoint).insert(0,GOLD,7,tx)==7,"direct reservation refused");
            pending=PlainItemTransactions.reserve(tx,null);
        }
        check(count(nativePort(endpoint),GOLD)==before,"premature write");
        getLogger().info("U71_EDGE direct staged=7 before="+before);
    }
    private void run(String name)throws ReflectiveOperationException{
        var level=GameEvents.server().overworld();
        switch(name){
            case "compact" -> compact(level);
            case "void" -> overflow(level);
            case "stage" -> stage(level);
            case "finish" -> {
                try {pending.commit();} finally {pending=null;}
                var direct=nativePort(tile(level,12));
                check(count(direct,GOLD)==7,"unrelated edit invalidated direct inventory");
                var moved=direct.extractItem(slot(direct,GOLD),7,false);
                check(GOLD.matches(moved) && moved.getCount()==7,"direct cleanup");
                ((Container)tile(level,15)).setItem(4,moved);
                getLogger().info("U71_EDGE direct committed=7");
            }
            case "stale" -> {
                boolean refused=false;
                try{pending.commit();}catch(ConcurrentModificationException ex){refused=true;}finally{pending=null;}
                check(refused && count(nativePort(tile(level,12)),GOLD)==0,"stale direct inventory accepted");
                getLogger().info("U71_EDGE direct replaced=true rejected=true new=0");
            }
            case "restored" -> {
                var compact=nativePort(tile(level,8));
                compressed(compact,1,9,81);
                var overflow=tile(level,10);
                var raw=nativePort(overflow);
                check(voidActive(overflow) && count(raw,SHARDS)==raw.getSlotLimit(1),"void state after restart");
                check(count(nativePort(tile(level,12)),GOLD)==0 && ((Container)tile(level,15)).getItem(0).isEmpty(),"empty source and replacement after restart");
                var held=((Container)tile(level,15)).getItem(4);
                check(GOLD.matches(held) && held.getCount()==7,"missing before replacement");
                getLogger().info("U71_EDGE restored compact=1/9/81 void="+count(raw,SHARDS)+" source=0 replacement=0 retained=7");
            }
            default -> throw new IllegalArgumentException(name);
        }
    }
    public boolean onCommand(CommandSender who, Command command,String label,String[] args){
        try{run(args[0]);}
        catch(Throwable failure){
            if(failure instanceof VirtualMachineError fatal)throw fatal;
            failure.printStackTrace();
            getLogger().severe("U71_EDGE FAILED "+args[0]+" "+failure);
        }
        return true;
    }
    public void onDisable(){if(pending!=null)pending.close();}
}
