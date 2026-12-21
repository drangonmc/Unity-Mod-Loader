package qa.review68;

import java.util.ConcurrentModificationException;
import mc.unity.adapter.forge.PlainItemTransactions;
import mc.unity.adapter.forge.GameEvents;
import net.minecraft.core.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.transaction.*;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** The plugin drives the two author-provided endpoints, without registering capabilities. */
public final class MixedProbe extends JavaPlugin {
    private static final BlockPos DRAWER=new BlockPos(17,201,10), CTRL=new BlockPos(19,201,10), CONNECTOR=new BlockPos(25,201,10);
    private static final ItemResource ITEM=ItemResource.of(Items.AMETHYST_SHARD);
    private PlainItemTransactions.Reservation quote;
    private int fixture;
    static IItemHandler forge(BlockEntity be){
        return ((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
    }
    private static int count(IItemHandler h) {
        int n=0; for(int i=0;i<h.getSlots();i++){var s=h.getStackInSlot(i);if(ITEM.matches(s))n+=s.getCount();}
        return n;
    }
    private static final class Ledger extends SnapshotJournal<Integer> {
        int quantity,commits;
        protected Integer createSnapshot(){return quantity;}
        protected void revertToSnapshot(Integer before){quantity=before;}
        protected void onRootCommit(Integer before){commits++;}
        void add(Transaction tx,int quantity){updateSnapshots(tx);this.quantity+=quantity;}
    }
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private int quoted;
    private int mixed(String action,ResourceHandler<ItemResource> fx,ResourceHandler<ItemResource> neo,
                      IItemHandler drawer,IItemHandler connector) {
        boolean reverse=action.endsWith("reverse");
        int start=count(drawer), other=count(connector);
        int amount;
        var ledger=new Ledger();
        boolean innerAbort=action.startsWith("inner-abort");
        boolean outerAbort=action.startsWith("outer-abort");
        boolean split=action.startsWith("split");
        try(var root=Transaction.openRoot()){
            ledger.add(root,100);
            if(split){
                check(fx.extract(1,ITEM,16,root)==16 && neo.insert(0,ITEM,16,root)==16,"outer 16");
                ledger.add(root,16);
                try(var inner=Transaction.open(root)){
                    check(fx.extract(1,ITEM,48,inner)==48 && neo.insert(0,ITEM,48,inner)==48,"child 48");
                    ledger.add(inner,48);
                    check(fx.getAmountAsInt(1)==0 && ledger.quantity==164,"split projection");
                }
                check(fx.getAmountAsInt(1)==48 && ledger.quantity==116 && neo.getAmountAsInt(0)==16,"child rollback kept parent");
                try(var inner=Transaction.open(root)){
                    check(fx.extract(1,ITEM,48,inner)==48 && neo.insert(0,ITEM,48,inner)==48,"restage 48");
                    ledger.add(inner,48);inner.commit();
                }
                amount=64;
            }else{
                try(var child=Transaction.open(root)){
                    amount=reverse ? ResourceHandlerUtil.moveStacking(neo,fx,ITEM::equals,64,child)
                                   : ResourceHandlerUtil.move(fx,neo,ITEM::equals,64,child);
                    ledger.add(child,amount);
                    check(ledger.quantity==100+amount && ledger.commits==0,"early commit");
                    if(!innerAbort)child.commit();
                }
            }
            check(count(drawer)==start,"Forge write escaped root");
            int delta=innerAbort?0:amount;
            check(ledger.quantity==100+delta && ledger.commits==0,"child did not merge");
            check(count(connector)==other+(reverse?-delta:delta),"native inventory delta");
            if(!outerAbort)root.commit();
        }
        int settled=innerAbort || outerAbort ? 0 : amount;
        check(ledger.quantity==(outerAbort?0:100+settled) && ledger.commits==(outerAbort?0:1),"mixed journal escaped rollback");
        check(count(drawer)==start+(reverse?settled:-settled) && count(connector)==other+(reverse?-settled:settled),"postcondition");
        getLogger().info("U68_MIXED "+action+" staged="+amount+" settled="+settled+" ledger="+ledger.quantity+" callbacks="+ledger.commits);
        return amount;
    }
    private int hold(boolean intoForge, ResourceHandler<ItemResource> fx,IItemHandler connector,
                     net.minecraft.server.level.ServerPlayer player) {
        check(player!=null && quote==null,"missing or busy initiator");
        try(var root=Transaction.openRoot()){
            int count;
            try(var child=Transaction.open(root)){
                if(intoForge){
                    var offered=connector.extractItem(0,64,true);
                    count=fx.insert(1,ITEM,offered.getCount(),child);
                    var taken=connector.extractItem(0,count,false);
                    check(taken.getCount()==count && ITEM.matches(taken),"source changed");
                }else{
                    int capacity=64-connector.insertItem(0,ITEM.toStack(64),true).getCount();
                    count=fx.extract(1,ITEM,capacity,child);
                    check(count>0 && connector.insertItem(0,ITEM.toStack(count),false).isEmpty(),"connector rejected");
                }
                child.commit();
            }
            quote=PlainItemTransactions.reserve(root,player);
            quoted=count;
            return count;
        }
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try{run(sender,args[0]);}catch(RuntimeException|Error ex){getLogger().log(java.util.logging.Level.SEVERE,"Mixed operation failed",ex);}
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
            case "external-change" -> {
                // A direct native write has already enlisted its own rollback journal.
                var ledger=new Ledger();
                ItemStack removed=ItemStack.EMPTY;
                boolean rejected=false;
                try(var root=Transaction.openRoot()){
                    ledger.add(root,100);
                    try(var child=Transaction.open(root)){
                        check(ResourceHandlerUtil.move(fx,neo,ITEM::equals,64,child)==64,"native mixed staging");
                        ledger.add(child,64);child.commit();
                    }
                    check(count(forge(n))==64 && count(drawer)==64,"missing pending native transfer");
                    removed=drawer.extractItem(1,9,false);
                    check(removed.getCount()==9 && ITEM.matches(removed),"competing change");
                    root.commit();
                }catch(ConcurrentModificationException conflict){rejected=true;}
                check(rejected && ledger.quantity==0 && ledger.commits==0 && count(forge(n))==0 && count(drawer)==55,
                    "rollback overwrote competing change or leaked native items");
                check(drawer.insertItem(0,removed,false).isEmpty(),"external return failed");
                getLogger().info("U68_CONFLICT direct foreign=0 drawer=55 external=9 native=0 restored=64");
            }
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
            case "forward","reverse","inner-abort-forward","inner-abort-reverse",
                 "outer-abort-forward","outer-abort-reverse","split-forward" -> amount=mixed(action,fx,neo,drawer,forge(n));
            case "hold-forward","hold-reverse" -> amount=hold(action.endsWith("reverse"),fx,forge(n),
                    GameEvents.server().getPlayerList().getPlayerByName(sender.getName()));
            case "abort" -> {quote.close();quote=null;}
            case "finish" -> {
                var ledger=new Ledger();
                try(var outer=Transaction.openRoot()){
                    ledger.add(outer,100);
                    try(var child=Transaction.open(outer)){
                        quote.enlist(child);
                        ledger.add(child,quoted);
                        child.commit();
                    }
                    check(ledger.quantity==100+quoted && ledger.commits==0,"reservation escaped");
                    outer.commit();
                    check(ledger.commits==1,"missing commit");
                    amount=quoted;
                }catch(ConcurrentModificationException rejected){
                    check(ledger.quantity==0 && ledger.commits==0,"foreign journal was not rolled back");
                    getLogger().info("U68_REFUSED "+rejected.getMessage()+" ledger=0 callbacks=0");
                }
                finally{quote.close();quote=null;}
            }
            case "counts" -> {}
            default -> throw new IllegalArgumentException(action);
        }
        getLogger().info("U68 "+action+" actor="+sender.getName()+" amount="+amount+" drawer="+count(drawer)+" controller="+count(direct)+" barrel="+count(forge(n)));
    }
}
