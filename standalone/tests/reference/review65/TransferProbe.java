package qa.review65;

import mc.unity.adapter.forge.GameEvents;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Test client of published APIs. No class transformation, provider or capability registration. */
public final class TransferProbe extends JavaPlugin implements Listener {
    static final BlockPos DRAWER = new BlockPos(17, 201, 10), CABINET = new BlockPos(20, 201, 10);
    boolean deny = true;
    int cancelled;
    public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void hopper(InventoryMoveItemEvent event){
        var dst=event.getDestination().getLocation();
        var src=event.getSource().getLocation();
        if (deny && (here(dst) || here(src))) {
            event.setCancelled(true);
            if (++cancelled == 1) getLogger().info("U65_HOPPER_CANCELLED");
        }
    }
    static boolean here(org.bukkit.Location loc){
        return loc != null && loc.getBlockX()==17 && loc.getBlockY()==201 && loc.getBlockZ()==10;
    }
    static void check(boolean ok,Object message){if(!ok)throw new IllegalStateException(String.valueOf(message));}
    static IItemHandler forge(BlockEntity be){
        return ((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
    }
    static ResourceHandler<ItemResource> neo(ServerLevel level,BlockEntity be){
        return Capabilities.Item.BLOCK.getCapability(level,be.getBlockPos(),be.getBlockState(),be,Direction.WEST);
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try { return operate(args,sender.getName()); } catch (RuntimeException | Error failure) { failure.printStackTrace(); throw failure; }
    }
    private boolean operate(String[] args,String senderName){
        ServerLevel level=GameEvents.server().overworld();
        var block=level.getBlockEntity(DRAWER);var cabinet=level.getBlockEntity(CABINET);
        var drawer=forge(block);var port=neo(level,block);var cabinetPort=forge(cabinet);
        var tool=new ItemStack(Items.DIAMOND_PICKAXE);tool.setDamageValue(17);var key=ItemResource.of(tool);
        check(!(drawer instanceof IItemHandlerModifiable),"Provider implements the setter extension");
        check(drawer.getClass().getProtectionDomain().getCodeSource().getLocation().equals(block.getClass().getProtectionDomain().getCodeSource().getLocation()),"Wrong provider origin");
        getLogger().info("U65_PROVIDER "+drawer.getClass().getName()+" "+drawer.getClass().getProtectionDomain().getCodeSource().getLocation());
        String action=args[0];
        switch(action){
            case "seed" -> {
                check(drawer.insertItem(0,tool.copy(),false).isEmpty(),"seed refused");
                check(key.matches(drawer.getStackInSlot(1)),"seed not visible");
            }
            case "forward-abort","forward-commit","reverse-abort","reverse-commit" -> {
                boolean forward=action.startsWith("forward");
                boolean commit=action.endsWith("-commit");
                {
                    try(var outer=Transaction.openRoot()){
                        try(var inner=Transaction.open(outer)){
                            if(forward){
                                check(port.extract(1,key,1,inner)==1,"Forge extraction refused");
                                check(cabinetPort.insertItem(0,tool.copy(),false).isEmpty(),"Tom insertion refused");
                            }else{
                                var take=cabinetPort.extractItem(0,1,false);
                                check(key.matches(take),"Tom extraction refused");
                                check(port.insert(1,ItemResource.of(take),1,inner)==1,"Forge insertion refused");
                            }
                            check(neo(level,block).getAmountAsInt(1)==(forward?0:1),"other view did not observe tentative write");
                            check(drawer.getStackInSlot(1).getCount()==(forward?1:0),"speculation leaked into native Forge inventory");
                            inner.commit();
                        }
                        if(commit)outer.commit();
                    }
                    boolean stored=forward!=commit;
                    check(stored ? key.matches(drawer.getStackInSlot(1)) && cabinetPort.getStackInSlot(0).isEmpty()
                                 : drawer.getStackInSlot(1).isEmpty() && key.matches(cabinetPort.getStackInSlot(0)),"commit/rollback mismatch");
                    getLogger().info("U65_TX "+action+" actor="+senderName+" commit="+commit+" drawer="+drawer.getStackInSlot(1).getCount()+" cabinet="+cabinetPort.getStackInSlot(0).getCount()+" damage=17");
                }
            }
            case "conflict" -> {
                ItemStack external;
                boolean rejected=false;
                try(var outer=Transaction.openRoot()){
                    check(port.extract(1,key,1,outer)==1,"could not stage conflict");
                    check(cabinetPort.insertItem(0,tool.copy(),false).isEmpty(),"could not stage cabinet");
                    external=drawer.extractItem(1,1,false);
                    check(key.matches(external),"external change missing");
                    try {outer.commit();} catch(java.util.ConcurrentModificationException expected){rejected=true;}
                }
                check(rejected && drawer.getStackInSlot(1).isEmpty() && cabinetPort.getStackInSlot(0).isEmpty(),"conflict was not atomic");
                check(drawer.insertItem(0,external,false).isEmpty(),"could not restore external item");
                try(var outer=Transaction.openRoot()){
                    try(var inner=Transaction.open(outer)){
                        check(port.extract(1,key,1,inner)==1,"nested withdrawal failed");
                    }
                    check(port.getAmountAsInt(1)==1,"inner abort did not restore outer view");
                    outer.commit();
                }
            }
            case "cancelled" -> check(cancelled>0,"No actual hopper cancellation");
            case "counts" -> {}
            default -> throw new IllegalArgumentException(action);
        }
        getLogger().info("U65_OK "+action+" drawer="+drawer.getStackInSlot(1).getCount()+" cabinet="+cabinetPort.getStackInSlot(0).getCount()+" drawerDamage="+drawer.getStackInSlot(1).getDamageValue());
        return true;
    }
}
