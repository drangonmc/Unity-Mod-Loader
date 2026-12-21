package qa.review67;

import java.util.ConcurrentModificationException;
import mc.unity.adapter.forge.BulkItemTransfer;
import mc.unity.adapter.forge.GameEvents;
import net.minecraft.core.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** The plugin drives the two author-provided endpoints, without registering capabilities. */
public final class BulkProbe extends JavaPlugin {
    private static final BlockPos DRAWER=new BlockPos(17,201,10), CTRL=new BlockPos(19,201,10), CONNECTOR=new BlockPos(25,201,10);
    private static final ItemResource ITEM=ItemResource.of(Items.AMETHYST_SHARD);
    private BulkItemTransfer.Reservation quote;
    private int fixture;
    static IItemHandler forge(BlockEntity be){
        return ((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
    }
    private static int count(IItemHandler h) {
        int n=0; for(int i=0;i<h.getSlots();i++){var s=h.getStackInSlot(i);if(ITEM.matches(s))n+=s.getCount();}
        return n;
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try{run(sender,args[0]);}catch(RuntimeException|Error ex){getLogger().log(java.util.logging.Level.SEVERE,"Bulk operation failed",ex);}
        return true;
    }
    public void onDisable(){if(quote!=null)quote.close();}
    private void run(CommandSender sender,String action) {
        var w=GameEvents.server().overworld();var f=w.getBlockEntity(CTRL);var n=w.getBlockEntity(CONNECTOR);
        var direct=forge(f);var drawer=forge(w.getBlockEntity(DRAWER));
        var neo=Capabilities.Item.BLOCK.unityRegistered(w,CONNECTOR,n.getBlockState(),n,Direction.WEST);
        if(direct instanceof IItemHandlerModifiable || direct.getClass().getProtectionDomain().getCodeSource()==null ||
            !direct.getClass().getProtectionDomain().getCodeSource().getLocation().equals(f.getClass().getProtectionDomain().getCodeSource().getLocation()) ||
            !neo.getClass().getProtectionDomain().getCodeSource().getLocation().equals(n.getClass().getProtectionDomain().getCodeSource().getLocation()))throw new AssertionError("wrong provider");
        var fx=Capabilities.Item.BLOCK.getCapability(w,CTRL,f.getBlockState(),f,Direction.WEST);
        int amount=0;
        switch(action){
            case "seed" -> {if(count(drawer)!=0 || !drawer.insertItem(0,ITEM.toStack(64),false).isEmpty())throw new AssertionError("seed refused");}
            case "chain-pull","chain-push" -> {
                var player=GameEvents.server().getPlayerList().getPlayerByName(sender.getName());
                var port=forge(w.getBlockEntity(new BlockPos(20,201,10)));
                var inv=player.getInventory();
                if(action.equals("chain-pull")){
                    if(!inv.getItem(3).isEmpty())throw new AssertionError("occupied player slot");
                    var stack=port.extractItem(1,64,false);
                    if(!ITEM.matches(stack))throw new AssertionError("wrong resource");
                    amount=stack.getCount();inv.setItem(3,stack);
                }else{
                    var stack=inv.getItem(3);
                    if(!ITEM.matches(stack))throw new AssertionError("empty player slot");
                    var left=port.insertItem(1,stack.copy(),false);
                    amount=stack.getCount()-left.getCount();inv.setItem(3,left);
                }
                player.containerMenu.broadcastChanges();
            }
            case "fill-forge" -> {
                if(count(drawer)!=0 || fixture!=0)throw new AssertionError("fixture must start empty");
                int capacity=drawer.getSlotLimit(1);
                if(capacity<=64 || capacity>1000000)throw new AssertionError("unexpected drawer capacity "+capacity);
                for(int remaining=capacity-7;remaining>0;){
                    int part=Math.min(64,remaining);
                    if(!drawer.insertItem(0,ITEM.toStack(part),false).isEmpty())throw new AssertionError("fixture insert");
                    fixture+=part;remaining-=part;
                }
                amount=fixture;
            }
            case "remove-fixture" -> {
                if(fixture<=0 || count(drawer)!=fixture+7)throw new AssertionError("fixture accounting");
                while(fixture>0){
                    var out=drawer.extractItem(1,Math.min(64,fixture),false);
                    if(!ITEM.matches(out) || out.getCount()<=0 || out.getCount()>fixture)throw new AssertionError("fixture removal");
                    amount+=out.getCount();fixture-=out.getCount();
                }
            }
            case "forward" -> amount=ResourceHandlerUtil.move(fx,neo,ITEM::equals,64,null);
            case "reverse" -> amount=ResourceHandlerUtil.moveStacking(neo,fx,ITEM::equals,64,null);
            case "hold-forward","hold-reverse" -> {
                if(quote!=null)throw new IllegalStateException("busy");
                quote=BulkItemTransfer.reserve(f,Direction.WEST,1,n,Direction.WEST,-1,ITEM,64,
                    action.endsWith("reverse"),GameEvents.server().getPlayerList().getPlayerByName(sender.getName()));
                amount=quote.amount();
            }
            case "abort" -> {quote.close();quote=null;}
            case "finish" -> {
                try{amount=quote.commit();}
                catch(ConcurrentModificationException rejected){getLogger().info("U67_REFUSED "+rejected.getMessage());}
                finally{quote.close();quote=null;}
            }
            case "counts" -> {}
            default -> throw new IllegalArgumentException(action);
        }
        getLogger().info("U67 "+action+" actor="+sender.getName()+" amount="+amount+" drawer="+count(drawer)+" controller="+count(direct)+" barrel="+count(forge(n)));
    }
}
