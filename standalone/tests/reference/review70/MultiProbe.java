package qa.review70;

import java.util.ConcurrentModificationException;
import mc.unity.adapter.forge.GameEvents;
import mc.unity.adapter.forge.PlainItemTransactions;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.*;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** Operates the author-provided ports. No capability registrations or provider substitution. */
public final class MultiProbe extends JavaPlugin {
    private static final ItemResource[] ITEMS = {ItemResource.of(Items.AMETHYST_SHARD),
        ItemResource.of(Items.LAPIS_LAZULI), ItemResource.of(Items.GOLD_NUGGET)};
    private PlainItemTransactions.Reservation reservation;
    private int reserved;
    private int fixture;

    private static final class Ledger extends SnapshotJournal<Integer> {
        int value, commits;
        protected Integer createSnapshot(){return value;}
        protected void revertToSnapshot(Integer snapshot){value=snapshot;}
        protected void onRootCommit(Integer initial){commits++;}
        void add(Transaction tx,int delta){updateSnapshots(tx);value+=delta;}
    }
    private static void check(boolean pass,String message){if(!pass)throw new IllegalStateException(message);}
    private static BlockEntity tile(ServerLevel w,int x){return w.getBlockEntity(new BlockPos(x,201,10));}
    private static IItemHandler forge(BlockEntity be){
        return ((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
    }
    private static ResourceHandler<ItemResource> port(BlockEntity be) {
        return Capabilities.Item.BLOCK.getCapability(be.getLevel(),be.getBlockPos(),be.getBlockState(),be,Direction.WEST);
    }
    private static int slot(IItemHandler h,ItemResource item){
        for(int i=0;i<h.getSlots();i++)if(item.matches(h.getStackInSlot(i)))return i;
        throw new IllegalStateException("Missing physical resource "+item+" in "+h.getClass()+" size "+h.getSlots());
    }
    private static int total(IItemHandler h,ItemResource item){
        int n=0;
        for(int i=0;i<h.getSlots();i++){
            var stack=h.getStackInSlot(i);
            if(item.matches(stack))n+=stack.getCount();
        }
        return n;
    }
    private static String stock(IItemHandler left,IItemHandler right) {
        return total(left,ITEMS[0])+","+total(left,ITEMS[1])+","+total(right,ITEMS[2]);
    }
    private static void seed(IItemHandler h,ItemResource item,int amount) {
        while(amount>0){
            int n=Math.min(64,amount);
            check(h.insertItem(0,item.toStack(n),false).isEmpty(),"initial insert");
            amount-=n;
        }
    }
    private static void original(Object provider,BlockEntity owner){
        check(!(provider instanceof IItemHandlerModifiable),"setter extension present");
        check(provider.getClass().getProtectionDomain().getCodeSource().getLocation().equals(
            owner.getClass().getProtectionDomain().getCodeSource().getLocation()),"foreign handler");
    }
    private static int transfer(BlockEntity machine,BlockEntity network,int index,boolean reverse,boolean delayed,Transaction tx){
        var item=ITEMS[index];
        int from=slot(forge(machine),item);
        var fx=port(machine);
        if(delayed){
            var viaForge=forge(network);
            if(reverse){
                var stack=viaForge.extractItem(index,64,true);
                check(item.matches(stack),"wrong remote item");
                int n=fx.insert(from,item,stack.getCount(),tx);
                var removed=viaForge.extractItem(index,n,false);
                check(removed.getCount()==n && item.matches(removed),"reverse mismatch");
                return n;
            }
            int capacity=64-viaForge.insertItem(index,item.toStack(64),true).getCount();
            int n=fx.extract(from,item,capacity,tx);
            check(n>0 && viaForge.insertItem(index,item.toStack(n),false).isEmpty(),"remote insert");
            return n;
        }
        var neo=port(network);
        if(reverse){
            int available=Math.min(64,neo.getAmountAsInt(index));
            int n=fx.insert(from,item,available,tx);
            check(neo.extract(index,item,n,tx)==n,"native extraction");
            return n;
        }
        int n=neo.insert(index,item,64,tx);
        check(fx.extract(from,item,n,tx)==n,"staged extraction");
        return n;
    }
    private void checkApi() {
        var fluids=net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES;
        var ingredients=net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_INGREDIENT_TYPES;
        var conditions=net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS;
        check(fluids.size()>=3 && ingredients.size()>=6 && conditions.size()>=9,"missing registry entries");
        getLogger().info("U70_REGISTRIES fluids="+fluids.size()+" ingredients="+ingredients.size()+" conditions="+conditions.size());
        var stack=new ItemStack(Items.CHEST);
        var component=net.minecraft.core.component.DataComponents.CONTAINER;
        var api=new net.neoforged.neoforge.items.ComponentItemHandler(
            (net.neoforged.neoforge.common.MutableDataComponentHolder)(Object)stack,component,3);
        check(api.insertItem(2,ITEMS[0].toStack(64),false).isEmpty(),"component insert");
        check(api.extractItem(2,7,true).getCount()==7 && api.getStackInSlot(2).getCount()==64,"component simulation");
        var taken=api.extractItem(2,7,false);
        var stored=NonNullList.withSize(3,ItemStack.EMPTY);
        stack.get(component).copyInto(stored);
        check(api.getStackInSlot(2).getCount()==57 && stored.get(2).getCount()==57,"component backing data");
        var a=new ItemStackHandler(2);var b=new ItemStackHandler(3);
        var combined=new net.minecraftforge.items.wrapper.CombinedInvWrapper(a,b);
        check(combined.insertItem(3,taken,false).isEmpty() && b.getStackInSlot(1).getCount()==7 &&
            a.getStackInSlot(1).isEmpty(),"combined slot routing");
        getLogger().info("U70_API component=57 combined=7 simulated=7");
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try{run(sender,args[0]);}
        catch(RuntimeException | Error failure){getLogger().log(java.util.logging.Level.SEVERE,"Network check failed",failure);}
        return true;
    }
    public void onDisable(){if(reservation!=null)reservation.close();}

    private void run(CommandSender sender,String action){
        var w=GameEvents.server().overworld();
        var drawer=tile(w,17);var controller=tile(w,19);var other=tile(w,23);var network=tile(w,25);
        var left=forge(drawer);var right=forge(tile(w,22));var rightPort=forge(other);var front=forge(controller);var remote=forge(network);
        original(front,controller);original(rightPort,other);
        original(Capabilities.Item.BLOCK.unityRegistered(w,network.getBlockPos(),network.getBlockState(),network,Direction.WEST),network);
        var ledger=new Ledger();
        int moved=0;
        if(action.equals("seed")){
            checkApi();
            getLogger().info("U70_NEO "+NeoApiWire.verify(w.registryAccess()));
            seed(left,ITEMS[0],96);seed(left,ITEMS[1],80);seed(right,ITEMS[2],72);
            getLogger().info("U70_PROVIDERS "+front.getClass().getName()+" "+right.getClass().getName()+" "+port(network).getClass().getName());
        }else if(action.equals("limit-forge")){
            int index=slot(left,ITEMS[1]);
            check(fixture==0 && total(left,ITEMS[1])==16,"fixture baseline");
            int extra=left.getSlotLimit(index)-7-16;
            check(extra>0 && extra<1000000,"unexpected test capacity");
            seed(left,ITEMS[1],extra);
            fixture=extra; moved=extra;
        }else if(action.equals("release-fixture")){
            int index=slot(left,ITEMS[1]);
            check(fixture>0 && total(left,ITEMS[1])==fixture+23,"fixture changed");
            while(fixture>0){
                var taken=left.extractItem(index,Math.min(64,fixture),false);
                check(ITEMS[1].matches(taken) && taken.getCount()>0 && taken.getCount()<=fixture,"fixture return");
                fixture-=taken.getCount();moved+=taken.getCount();
            }
        }else if(action.equals("finish")){
            try(var root=Transaction.openRoot()){
                ledger.add(root,1000);
                try(var child=Transaction.open(root)){
                    reservation.enlist(child);ledger.add(child,reserved);child.commit();
                }
                root.commit();moved=reserved;
            }catch(ConcurrentModificationException rejected){
                check(ledger.commits==0 && ledger.value==0,"ledger not rolled back");
                getLogger().info("U70_REFUSED "+rejected.getMessage());
            }finally{reservation.close();reservation=null;}
        }else if(action.equals("alias")){
            // The last port aliases the first through a different author capability.
            // Its stale read is detectable only after the first two physical writes.
            boolean refused=false;
            try(var root=Transaction.openRoot()){
                ledger.add(root,1000);
                check(port(controller).extract(slot(front,ITEMS[0]),ITEMS[0],19,root)==19,"alias first");
                check(port(other).extract(slot(right,ITEMS[2]),ITEMS[2],13,root)==13,"alias second");
                check(port(drawer).extract(slot(left,ITEMS[0]),ITEMS[0],11,root)==11,"alias third");
                check(port(network).insert(0,ITEMS[0],30,root)==30 && port(network).insert(2,ITEMS[2],13,root)==13,"alias native");
                root.commit();
            }catch(ConcurrentModificationException ex){refused=true;}
            check(refused && ledger.value==0 && ledger.commits==0,"aliased batch was accepted");
            getLogger().info("U70_ALIAS compensated");
        }else if(!action.equals("counts")){
            boolean reverse=action.endsWith("reverse");
            boolean hold=action.startsWith("hold");
            boolean rollback=action.startsWith("rollback");
            boolean childAbort=action.startsWith("child-abort");
            String initial=stock(left,right);
            int first,second,third;
            try(var root=Transaction.openRoot()){
                if(!hold)ledger.add(root,1000);
                first=transfer(controller,network,0,reverse,hold,root);
                if(!hold)ledger.add(root,first);
                try(var inner=Transaction.open(root)){
                    second=transfer(controller,network,1,reverse,hold,inner);
                    var endpoint=action.equals("hold-direct-forward") ? tile(w,22) : other;
                    third=transfer(endpoint,network,2,reverse,hold,inner);
                    if(!hold)ledger.add(inner,second+third);
                    if(!childAbort)inner.commit();
                }
                check(initial.equals(stock(left,right)),"speculative Forge write");
                moved=first+(childAbort?0:second+third);
                if(hold){
                    var player=GameEvents.server().getPlayerList().getPlayerByName(sender.getName());
                    check(player!=null && reservation==null,"reservation ownership");
                    reservation=PlainItemTransactions.reserve(root,player);reserved=moved;
                }else{
                    check(ledger.value==1000+moved && ledger.commits==0,"child settlement");
                    if(!rollback)root.commit();
                }
            }
            if(!hold)check(ledger.value==(rollback?0:1000+moved) && ledger.commits==(rollback?0:1),"root settlement");
            getLogger().info("U70_PARTS "+action+" "+first+","+second+","+third);
        }
        getLogger().info("U70 "+action+" actor="+sender.getName()+" amount="+moved+" physical="+stock(left,right)+
            " ports="+stock(front,rightPort)+" network="+stock(remote,remote)+" ledger="+ledger.value+" commits="+ledger.commits);
    }
}
