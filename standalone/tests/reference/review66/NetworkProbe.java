package qa.review66;

import java.util.ConcurrentModificationException;
import mc.unity.adapter.forge.GameEvents;
import mc.unity.adapter.forge.PlainItemTransactions;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** Operates the two network ports supplied by the original mods. No capability providers. */
public final class NetworkProbe extends JavaPlugin {
    static final BlockPos DRAWER=new BlockPos(17,201,10), CTRL=new BlockPos(19,201,10),
        CONNECTOR=new BlockPos(25,201,10), BARREL=new BlockPos(26,201,10);
    private PlainItemTransactions.Reservation quote;
    private static void require(boolean v,String message){if(!v)throw new IllegalStateException(message);}
    private static ItemStack tool(){
        var s=new ItemStack(Items.DIAMOND_PICKAXE);s.setDamageValue(17);return s;
    }
    private static IItemHandler forge(BlockEntity be){
        return ((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
    }
    private static ResourceHandler<ItemResource> neo(ServerLevel w,BlockEntity be) {
        return Capabilities.Item.BLOCK.getCapability(w,be.getBlockPos(),be.getBlockState(),be,Direction.WEST);
    }
    private static int matching(IItemHandler h) {
        int count=0;
        for(int i=0;i<h.getSlots();i++)if(ItemStack.isSameItemSameComponents(h.getStackInSlot(i),tool()))count+=h.getStackInSlot(i).getCount();
        return count;
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try { run(sender,args[0]);return true; }
        catch(RuntimeException|Error failure){getLogger().log(java.util.logging.Level.SEVERE,"Network operation failed",failure);return true;}
    }
    public void onDisable(){if(quote!=null)quote.close();}
    private void run(CommandSender sender,String action){
        var w=GameEvents.server().overworld();
        if(action.startsWith("finish")){
            String outcome="committed";
            try{quote.commit();}catch(ConcurrentModificationException ex){outcome=ex.getMessage();}
            finally{quote.close();quote=null;}
            getLogger().info("U66_FINISH "+outcome);
            return;
        }
        var a=w.getBlockEntity(CTRL);var b=w.getBlockEntity(CONNECTOR);
        var d=w.getBlockEntity(DRAWER);
        var drawer=forge(d);var controller=forge(a);var nativeNeo=Capabilities.Item.BLOCK.unityRegistered(w,CONNECTOR,w.getBlockState(CONNECTOR),b,Direction.WEST);
        var cabinet=forge(b);var port=neo(w,a);
        require(!(controller instanceof IItemHandlerModifiable),"test requires ordinary Forge IItemHandler");
        require(controller.getClass().getProtectionDomain().getCodeSource().getLocation().equals(a.getClass().getProtectionDomain().getCodeSource().getLocation()),"Foreign Forge provider");
        require(nativeNeo!=null && nativeNeo.getClass().getProtectionDomain().getCodeSource().getLocation().equals(b.getClass().getProtectionDomain().getCodeSource().getLocation()),"Foreign NeoForge provider");
        var p=GameEvents.server().getPlayerList().getPlayerByName(sender.getName());
        var key=ItemResource.of(tool());
        if(action.equals("contracts")){
            var empty=net.minecraft.core.NonNullList.withSize(2,ItemStack.EMPTY);
            var local=new ItemStackHandler(empty);
            var data=local.serializeNBT(w.registryAccess());
            local.setStackInSlot(1,tool());
            local.deserializeNBT(w.registryAccess(),data);
            require(local.getSlots()==2 && local.getStackInSlot(1).isEmpty() && empty.get(1).isEmpty(),"sparse inventory restore");
            try(var outer=Transaction.openRoot()){
                try(var inner=Transaction.open(outer)){
                    require(port.extract(1,key,1,inner)==1,"nested controller extraction");
                    require(neo(w,a).getAmountAsInt(1)==0,"new capability view missed staged extraction");
                }
                require(neo(w,a).getAmountAsInt(1)==1,"inner abort");
                try(var inner=Transaction.open(outer)){
                    require(port.extract(1,key,1,inner)==1,"nested restage");
                    require(cabinet.insertItem(0,tool(),false).isEmpty(),"nested connector insertion");
                    inner.commit();
                }
            }
            require(matching(drawer)==1 && matching(cabinet)==0,"outer abort");
            // A ticket cannot detach a caller's independent native journal.
            var nativeInv=neo(w,w.getBlockEntity(BARREL));
            try(var tx=Transaction.openRoot()){
                require(port.extract(1,key,1,tx)==1 && nativeInv.insert(0,key,1,tx)==1,"foreign journal setup");
                boolean denied=false;
                try{PlainItemTransactions.reserve(tx,p);}catch(IllegalStateException expected){denied=true;}
                require(denied,"non-isolatable reservation escaped");
            }
            require(matching(drawer)==1 && matching(cabinet)==0,"foreign rollback");
        }else if(action.equals("seed")){
            require(drawer.insertItem(0,tool(),false).isEmpty(),"seed refused");
        }else if(action.startsWith("chain-")){
            var remote=w.getBlockEntity(new BlockPos(20,201,10));
            var link=forge(remote);
            var nativeStorage=neo(w,w.getBlockEntity(BARREL));
            boolean forward=!action.equals("chain-reverse");
            try(var tx=Transaction.openRoot()){
                if(forward){
                    var received=link.extractItem(1,1,false);
                    require(key.matches(received),"nested connector could not extract through controller");
                    require(nativeStorage.insert(0,key,1,tx)==1,"barrel insertion");
                }else{
                    require(nativeStorage.extract(0,key,1,tx)==1,"barrel extraction");
                    require(link.insertItem(1,tool(),false).isEmpty(),"nested connector could not insert through controller");
                }
                if(!action.equals("chain-abort"))tx.commit();
            }
        }else if(action.contains("forward") || action.contains("reverse")){
            boolean forward=action.contains("forward");
            try(var tx=Transaction.openRoot()){
                if(forward){
                    require(port.extract(1,key,1,tx)==1,"controller extraction");
                    require(cabinet.insertItem(0,tool(),false).isEmpty(),"connector insertion");
                }else{
                    var s=cabinet.extractItem(0,1,false);
                    require(key.matches(s),"connector extraction");
                    require(port.insert(1,key,1,tx)==1,"controller insertion");
                }
                require(matching(drawer)==(forward?1:0),"speculative write reached drawer");
                var physical=(net.minecraft.world.Container)w.getBlockEntity(BARREL);
                require(physical.getItem(0).getCount()==(forward?0:1),"speculative write reached remote barrel");
                if(action.startsWith("hold")){
                    require(quote==null,"outstanding reservation");
                    quote=PlainItemTransactions.reserve(tx,p);
                }else if(action.startsWith("commit"))tx.commit();
            }
        }
        getLogger().info("U66 "+action+" actor="+sender.getName()+" drawer="+matching(drawer)+
            " controller="+matching(controller)+" network="+matching(cabinet)+" slots="+controller.getSlots()+"/"+cabinet.getSlots());
    }
}
