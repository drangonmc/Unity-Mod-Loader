package mc.unity.adapter.forge;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.*;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Preserve the selected side and the caller's transaction when crossing platform APIs. */
public final class ItemTransfers {
    private record Query(BlockEntity entity,Direction side){}
    private static final ThreadLocal<Set<Query>> resolving=ThreadLocal.withInitial(HashSet::new);
    private static boolean live(BlockEntity be){
        return !be.isRemoved() && be.getLevel() instanceof ServerLevel level && level.getServer().isSameThread();
    }
    public static ResourceHandler<ItemResource> fromForge(BlockEntity be,Direction side){
        if(!live(be))return null;
        var key=new Query(be,side);var path=resolving.get();
        if(!path.add(key))return null;
        try{
            var opt=((ICapabilityProvider)be).getCapability(ForgeCapabilities.ITEM_HANDLER,side);
            var handler=opt==null?null:opt.orElse(null);
            if(handler==null || handler instanceof NeoSlots || InventoryCaps.synthesized(handler))return null;
            return new ForgeSlots(be,side,opt,handler);
        }finally{path.remove(key);if(path.isEmpty())resolving.remove();}
    }
    static IItemHandler fromNeo(BlockEntity be,Direction side,java.util.function.BooleanSupplier present){
        if(!live(be))return null;
        // Search registered handlers only, as fallback lookup can re-enter this bridge.
        var nativeHandler=Capabilities.Item.BLOCK.unityRegistered(be.getLevel(),be.getBlockPos(),be.getBlockState(),be,side);
        return nativeHandler==null?null:new NeoSlots(be,side,present);
    }
    private record NeoSlots(BlockEntity owner,Direction side,java.util.function.BooleanSupplier present) implements IItemHandler {
        ResourceHandler<ItemResource> handler(){return live(owner) && present.getAsBoolean()?Capabilities.Item.BLOCK.unityRegistered(owner.getLevel(),owner.getBlockPos(),owner.getBlockState(),owner,side):null;}
        public int getSlots(){var h=handler();return h==null?0:h.size();}
        PlainItemTransactions.Port port(){return new PlainItemTransactions.Port(owner,side,false);}
        public ItemStack getStackInSlot(int i){
            var h=handler();return h==null ? ItemStack.EMPTY : PlainItemTransactions.projected(port(),i,h.getResource(i).toStack(h.getAmountAsInt(i)));
        }
        public boolean isItemValid(int i,ItemStack s){var h=handler();return h!=null && !s.isEmpty() && h.isValid(i,ItemResource.of(s));}
        public int getSlotLimit(int i){var h=handler();return h==null?0:h.getCapacityAsInt(i,h.getResource(i));}
        public ItemStack insertItem(int i,ItemStack input,boolean simulate){
            var h=handler();if(h==null || input.isEmpty())return input;
            var outer=Transaction.getCurrentOpenedTransaction();
            if(outer!=null){
                int moved=PlainItemTransactions.stage(port(),present,i,ItemResource.of(input),input.getCount(),true,simulate,outer);
                return moved==0 ? input : input.copyWithCount(input.getCount()-moved);
            }
            try(var tx=Transaction.open(Transaction.getCurrentOpenedTransaction())){
                int moved=h.insert(i,ItemResource.of(input),input.getCount(),tx);
                if(moved<0 || moved>input.getCount())throw new IllegalStateException("Invalid NeoForge insertion count");
                if(!simulate)tx.commit();
                return moved==0?input:input.copyWithCount(input.getCount()-moved);
            }
        }
        public ItemStack extractItem(int i,int amount,boolean simulate){
            var h=handler();if(h==null || amount<=0)return ItemStack.EMPTY;
            var value=h.getResource(i);if(value.isEmpty())return ItemStack.EMPTY;
            var outer=Transaction.getCurrentOpenedTransaction();
            if(outer!=null)return value.toStack(PlainItemTransactions.stage(port(),present,i,value,amount,false,simulate,outer));
            try(var tx=Transaction.open(Transaction.getCurrentOpenedTransaction())){
                int moved=h.extract(i,value,amount,tx);
                if(moved<0 || moved>amount)throw new IllegalStateException("Invalid NeoForge extraction count");
                if(!simulate)tx.commit();
                return value.toStack(moved);
            }
        }
    }
    private static final ThreadLocal<IdentityHashMap<IItemHandlerModifiable, WritableJournal>> journals=new ThreadLocal<>();
    static void endRoot(){journals.remove();}
    private static WritableJournal journal(BlockEntity owner,IItemHandlerModifiable slots) {
        var byHandler=journals.get();
        if(byHandler==null){byHandler=new IdentityHashMap<>();journals.set(byHandler);}
        return byHandler.computeIfAbsent(slots,key->new WritableJournal(owner,key));
    }
    private static final class WritableJournal extends SnapshotJournal<List<ItemStack>> {
        private final BlockEntity owner;
        private final IItemHandlerModifiable slots;
        WritableJournal(BlockEntity owner,IItemHandlerModifiable slots){this.owner=owner;this.slots=slots;}
        protected List<ItemStack> createSnapshot(){
            var snapshot=new ArrayList<ItemStack>(slots.getSlots());
            for(int i=0;i<slots.getSlots();i++)snapshot.add(slots.getStackInSlot(i).copy());
            return snapshot;
        }
        protected void revertToSnapshot(List<ItemStack> snapshot){
            for(int i=0;i<snapshot.size();i++)
                if(!ItemStack.matches(slots.getStackInSlot(i),snapshot.get(i)))slots.setStackInSlot(i,snapshot.get(i));
        }
        protected void onRootCommit(List<ItemStack> snapshot){owner.setChanged();}
    }
    private static final class ForgeSlots implements ResourceHandler<ItemResource> {
        final Direction side; final BlockEntity owner;final LazyOptional<?> token;final IItemHandler slots;
        ForgeSlots(BlockEntity owner,Direction side,LazyOptional<?> token,IItemHandler slots){this.side=side;this.owner=owner;this.token=token;this.slots=slots;}
        boolean available(){return live(owner) && token.isPresent();}
        PlainItemTransactions.Port port(){return new PlainItemTransactions.Port(owner,side,true);}
        ItemStack stack(int i){return PlainItemTransactions.projected(port(),i,slots.getStackInSlot(i));}
        public int size(){return available()?slots.getSlots():0;}
        public ItemResource getResource(int i){return available()?ItemResource.of(stack(i)):ItemResource.EMPTY;}
        public long getAmountAsLong(int i){return available()?stack(i).getCount():0;}
        public boolean isValid(int i,ItemResource value){return available() && (value.isEmpty() || slots.isItemValid(i,value.toStack()));}
        public long getCapacityAsLong(int i,ItemResource value){return isValid(i,value)?slots.getSlotLimit(i):0;}
        public int insert(int i,ItemResource value,int amount,TransactionContext tx){
            if(amount<0 || value.isEmpty())throw new IllegalArgumentException("Invalid insertion");
            if(amount==0 || !available())return 0;
            if(!(slots instanceof IItemHandlerModifiable writable))
                return PlainItemTransactions.stage(port(),token::isPresent,i,value,amount,true,false,tx);
            if(slots.insertItem(i,value.toStack(amount),true).getCount()==amount)return 0;
            journal(owner,writable).updateSnapshots(tx);
            var left=slots.insertItem(i,value.toStack(amount),false);
            if(left.getCount()>amount || !left.isEmpty() && !value.matches(left))throw new IllegalStateException("Invalid Forge remainder");
            return amount-left.getCount();
        }
        public int extract(int i,ItemResource value,int amount,TransactionContext tx){
            if(amount<0 || value.isEmpty())throw new IllegalArgumentException("Invalid extraction");
            if(amount==0 || !available())return 0;
            if(!(slots instanceof IItemHandlerModifiable writable))
                return PlainItemTransactions.stage(port(),token::isPresent,i,value,amount,false,false,tx);
            if(!value.matches(slots.getStackInSlot(i)))return 0;
            if(slots.extractItem(i,amount,true).isEmpty())return 0;
            journal(owner,writable).updateSnapshots(tx);
            var taken=slots.extractItem(i,amount,false);
            if(taken.getCount()>amount || !taken.isEmpty() && !value.matches(taken))throw new IllegalStateException("Invalid Forge extraction");
            return taken.getCount();
        }
    }
}
