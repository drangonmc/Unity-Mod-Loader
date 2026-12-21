package mc.unity.plugins;

import java.util.*;
import mc.unity.core.HopperTransfers.Endpoint;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.bukkit.Location;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

final class InventoryMoves {
    static ItemStack fire(Host host,Endpoint from,Endpoint to,ItemStack original,boolean push){
        var event=new InventoryMoveItemEvent(inventory(host,from),new BlockViews.Stack(original),inventory(host,to),push);
        host.fire(event);
        return event.isCancelled()?null:BlockViews.Stack.nativeCopy(event.getItem());
    }
    static Inventory inventory(Host host,Endpoint endpoint){
        var raw=endpoint.container();
        var be=endpoint.entity();
        var inv=endpoint.storage();
        var at=endpoint.pos();
        var location=new Location(host.views.world(endpoint.world()),at.getX(),at.getY(),at.getZ());
        InventoryType type=be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity?InventoryType.HOPPER:
            be instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity?InventoryType.BARREL:InventoryType.CHEST;
        Inventory[] self=new Inventory[1];
        Class<? extends org.bukkit.block.Container> holderType=be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity?org.bukkit.block.Hopper.class:
            be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity?org.bukkit.block.Chest.class:
            be instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity?org.bukkit.block.Barrel.class:org.bukkit.block.Container.class;
        var holder=Views.of(holderType,"container",be==null?raw:be,(m,a)->switch(m){
            case "getInventory","getSnapshotInventory"->self[0];
            case "getLocation"->location.clone();case "getWorld"->location.getWorld();case "getBlock"->location.getBlock();
            case "getX"->at.getX();case "getY"->at.getY();case "getZ"->at.getZ();case "getType"->location.getBlock().getType();case "isPlaced"->true;
            default -> throw Views.unsupported("Inventory holder",m);
        });
        self[0]=Views.of(Inventory.class,"transfer inventory",be==null?raw:be,(m,a)->switch(m){
            case "getType"->type;case "getHolder"->{
                if (raw instanceof net.minecraft.world.entity.Entity e)
                    yield host.views.entity(e) instanceof InventoryHolder owner ? owner : null;
                yield holder;
            }case "getLocation"->location.clone();
            case "getSize"->raw==null?inv.size():raw.getContainerSize();
            case "getMaxStackSize"->raw==null?64:raw.getMaxStackSize();
            case "getItem"->{int i=(int)a[0];if(i<0 || i>=self[0].getSize())yield null;
                var stack=raw!=null?raw.getItem(i):inv.getResource(i).toStack(inv.getAmountAsInt(i));
                yield stack.isEmpty()?null:raw==null?new BlockViews.Stack(stack):BlockViews.Stack.mirror(stack,raw::setChanged,v->{raw.setItem(i,v);raw.setChanged();});}
            case "getContents","getStorageContents"->{var contents=new org.bukkit.inventory.ItemStack[self[0].getSize()];
                for(int i=0;i<contents.length;i++)contents[i]=self[0].getItem(i);yield contents;}
            case "setItem"->{int i=(int)a[0];var item=BlockViews.Stack.nativeCopy((org.bukkit.inventory.ItemStack)a[1]);
                if(raw!=null){raw.setItem(i,item);raw.setChanged();}
                else try(var tx=Transaction.open(Transaction.getCurrentOpenedTransaction())){
                    int count=inv.getAmountAsInt(i);
                    if(count>0 && inv.extract(i,inv.getResource(i),count,tx)!=count)throw new IllegalArgumentException("Slot rejects removal");
                    if(!item.isEmpty() && inv.insert(i,ItemResource.of(item),item.getCount(),tx)!=item.getCount())throw new IllegalArgumentException("Slot rejects item");
                    tx.commit();
                }
                yield null;}
            case "isEmpty"->{boolean empty=true;for(int i=0;i<self[0].getSize();i++)if(self[0].getItem(i)!=null){empty=false;break;}yield empty;}
            default->throw Views.unsupported("TransferInventory",m);
        });
        return self[0];
    }
}
