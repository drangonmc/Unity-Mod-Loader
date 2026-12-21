package mc.unity.adapter.forge;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Settle a single ordinary Forge write against exactly the prefix accepted by a journaled native endpoint. */
public final class BulkItemTransfer {
    private final PlainItemTransactions.Port forge;
    private final Supplier<ResourceHandler<ItemResource>> nativePort;
    private final int forgeSlot, nativeSlot;
    private final boolean intoForge, stacking;
    private final ItemResource item;
    private final int limit;
    private BulkItemTransfer(PlainItemTransactions.Port forge, int slot, Supplier<ResourceHandler<ItemResource>> nativePort,
                             int nativeSlot, ItemResource item, int amount, boolean intoForge, boolean stacking) {
        this.forge=forge; this.forgeSlot=slot; this.nativePort=nativePort; this.nativeSlot=nativeSlot;
        this.item=item; this.limit=Math.min(amount,Math.min(net.minecraft.world.item.Item.ABSOLUTE_MAX_STACK_SIZE,item.toStack().getMaxStackSize()));
        this.intoForge=intoForge; this.stacking=stacking;
    }

    private static ConcurrentModificationException conflict() {
        return new ConcurrentModificationException("Item transfer route or stock changed before commit");
    }
    private IItemHandler sourceForge() {
        var h=forge.live()?forge.forgeHandler():null;
        if(h==null || forgeSlot<0 || forgeSlot>=h.getSlots())throw conflict();
        return h;
    }
    private ResourceHandler<ItemResource> sourceNative(){
        var h=nativePort.get();
        if(h==null || nativeSlot>=h.size())throw conflict();
        return h;
    }
    private int previewForge(IItemHandler handler,int amount) {
        if(!intoForge && !item.matches(handler.getStackInSlot(forgeSlot)))return 0;
        return PlainItemTransactions.move(handler,forgeSlot,item,amount,intoForge,true);
    }
    private int nativeMove(ResourceHandler<ItemResource> h,int n,Transaction tx) {
        int moved;
        if(nativeSlot>=0) moved=intoForge?h.extract(nativeSlot,item,n,tx):h.insert(nativeSlot,item,n,tx);
        else if(intoForge)moved=h.extract(item,n,tx);
        else moved=stacking?ResourceHandlerUtil.insertStacking(h,item,n,tx):h.insert(item,n,tx);
        if(moved<0 || moved>n)throw new IllegalStateException("Invalid reported NeoForge inventory result");
        if(PlainItemTransactions.pendingForge())throw new OpaqueDelegate();
        return moved;
    }
    private static final class OpaqueDelegate extends RuntimeException {}
    private int preview(IItemHandler f,ResourceHandler<ItemResource> h,Transaction tx) {
        int offered=previewForge(f,limit);
        if(offered==0)return 0;
        try(var probe=Transaction.open(tx)){return nativeMove(h,offered,probe);}
    }

    private record SlotState(ItemResource item,long amount) {}
    private record InventoryState(Class<?> type,List<SlotState> slots) {}
    private InventoryState nativeState(ResourceHandler<ItemResource> h) {
        var slots=new ArrayList<SlotState>();
        for(int i=0;i<h.size();i++)slots.add(new SlotState(h.getResource(i),h.getAmountAsLong(i)));
        return new InventoryState(h.getClass(),slots);
    }
    private InventoryState forgeState(IItemHandler h) {
        var slots=new ArrayList<SlotState>();
        for(int i=0;i<h.getSlots();i++){
            var stack=h.getStackInSlot(i);
            slots.add(new SlotState(ItemResource.of(stack),stack.getCount()));
        }
        return new InventoryState(h.getClass(),slots);
    }

    /** Leave a native savepoint after each unit until the ordinary handler reports its final count. */
    static int settlePrefix(Transaction parent, int requested, int prepared, Predicate<Transaction> prepareOne,
                            IntUnaryOperator settleForge) {
        if(prepared < requested) {
            try(var child=Transaction.open(parent)) {
                if(prepareOne.test(child)) {
                    int actual=settlePrefix(child,requested,prepared+1,prepareOne,settleForge);
                    if(actual>prepared) child.commit();
                    return actual;
                }
            }
        }
        return prepared==0 ? 0 : settleForge.applyAsInt(prepared);
    }
    private int complete(int amount, InventoryState original, Runnable validateRoute) {
        if(amount==0)return 0;
        var nativeHandler=sourceNative();
        try(var root=Transaction.openRoot()) {
            var writes=new ForgeWriteJournal();
            var protection=new net.neoforged.neoforge.transfer.transaction.SnapshotJournal<Boolean>() {
                protected Boolean createSnapshot(){return Boolean.TRUE;}
                protected void revertToSnapshot(Boolean before){
                    var failure=new IllegalStateException("Forge transfer rollback failed");
                    writes.rollback(failure);
                    if(failure.getSuppressed().length!=0)throw failure;
                }
                protected void onRootCommit(Boolean before){
                    if(forge.live())forge.owner().setChanged();
                }
            };
            protection.updateSnapshots(root);
            int moved=settlePrefix(root,amount,0,tx->nativeMove(nativeHandler,1,tx)==1,prepared->{
                validateRoute.run();
                var f=sourceForge();
                if(!original.equals(forgeState(f)) || previewForge(f,prepared)!=prepared)throw conflict();
                validateRoute.run();
                return writes.terminal(f,forgeSlot,item,prepared,intoForge,true);
            });
            if(moved>0)root.commit();
            return moved;
        }
    }

    /** A player or a machine may retain this quote across ticks. commit returns the actual count. */
    public static final class Reservation implements AutoCloseable {
        private final Thread thread=Thread.currentThread();
        private final BulkItemTransfer transfer;
        private final ServerPlayer player;
        private final InventoryRoutes.Watch forgeRoute,nativeRoute;
        private final InventoryState forgeStock,nativeStock;
        private final int quoted;
        private boolean closed;
        private Reservation(BulkItemTransfer transfer,BlockEntity nativeOwner,ServerPlayer player) {
            this.transfer=transfer; this.player=player;
            var scope=InventoryRoutes.enterTicker(transfer.forge.owner());
            try {
                var f=transfer.sourceForge();
                forgeStock=transfer.forgeState(f);
                var nativeScope=InventoryRoutes.enterTicker(nativeOwner);
                try {
                    var h=transfer.sourceNative();
                    nativeStock=transfer.nativeState(h);
                    try(var tx=Transaction.openRoot()){quoted=transfer.preview(f,h,tx);}
                } finally { InventoryRoutes.leave(nativeScope); }
            } finally { InventoryRoutes.leave(scope); }
            forgeRoute=InventoryRoutes.watch(transfer.forge.owner());
            nativeRoute=InventoryRoutes.watch(nativeOwner);
        }
        public int amount(){return quoted;}
        private void checkThread(){if(Thread.currentThread()!=thread)throw new IllegalStateException("Wrong inventory thread");}
        private void routes(){forgeRoute.validate();nativeRoute.validate();}
        public int commit(){
            checkThread();
            if(closed)throw new IllegalStateException("Closed inventory reservation");
            closed=true;
            if(player!=null && (player.connection==null || !player.connection.isAcceptingMessages() ||
                player.level().getServer().getPlayerList().getPlayer(player.getUUID())!=player))
                throw new ConcurrentModificationException("Transfer initiator disconnected");
            routes();
            if(!forgeStock.equals(transfer.forgeState(transfer.sourceForge())) ||
               !nativeStock.equals(transfer.nativeState(transfer.sourceNative())))throw conflict();
            return transfer.complete(quoted,forgeStock,this::routes);
        }
        public void close(){checkThread();closed=true;}
    }
    public static Reservation reserve(BlockEntity forge,Direction forgeFace,int forgeSlot,BlockEntity neo,Direction neoFace,
                                      int nativeSlot,ItemResource item,int requested,boolean intoForge,ServerPlayer player) {
        var f=new PlainItemTransactions.Port(forge,forgeFace,true);
        var n=new PlainItemTransactions.Port(neo,neoFace,false);
        if(!f.live() || !n.live() || item.isEmpty() || requested<0 || nativeSlot < -1)throw new IllegalArgumentException("Invalid inventory reservation");
        return new Reservation(new BulkItemTransfer(f,forgeSlot,()->n.live()?n.neoHandler():null,nativeSlot,item,requested,intoForge,false),neo,player);
    }

    /** Public compatibility entry. The SDK loop owns aggregation, journal preparation and crash context. */
    public static <T extends Resource> int moveNow(ResourceHandler<T> from,ResourceHandler<T> to,
                                                   Predicate<T> filter,int amount,boolean stacking) {
        if(ItemTransfers.ordinary(from)==ItemTransfers.ordinary(to))return -1;
        return stacking ? ResourceHandlerUtil.moveStacking(from,to,filter,amount,null)
                        : ResourceHandlerUtil.move(from,to,filter,amount,null);
    }
}
