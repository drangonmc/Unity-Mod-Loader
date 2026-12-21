package qa.review64;

import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.event.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.transaction.Transaction;

@Mod("transferwitness")
public final class Machines {
    static final BlockPos DRAWER=new BlockPos(17,201,10), MACHINE=new BlockPos(14,202,10);
    // A test-only Forge provider exposes the author's real drawer contents through a sided modifiable API.
    private record Drawer(Container contents) implements IItemHandlerModifiable {
        public int getSlots(){return contents.getContainerSize();}
        public int getSlotLimit(int i){return 64;}
        public boolean isItemValid(int i,ItemStack stack){return true;}
        public ItemStack getStackInSlot(int i){return contents.getItem(i);}
        public void setStackInSlot(int i,ItemStack stack){contents.setItem(i,stack);contents.setChanged();}
        public ItemStack insertItem(int i,ItemStack value,boolean simulate){
            var old=getStackInSlot(i);
            if(!old.isEmpty()&&!ItemStack.isSameItemSameComponents(old,value))return value;
            int n=Math.min(value.getCount(),value.getMaxStackSize()-old.getCount());
            if(n>0&&!simulate)setStackInSlot(i,value.copyWithCount(old.getCount()+n));
            return value.copyWithCount(value.getCount()-n);
        }
        public ItemStack extractItem(int i,int amount,boolean simulate){
            var old=getStackInSlot(i);int n=Math.min(amount,old.getCount());var result=old.copyWithCount(n);
            if(!simulate&&n>0)setStackInSlot(i,old.copyWithCount(old.getCount()-n));return result;
        }
    }
    public Machines(FMLJavaModLoadingContext ctx){
        AttachCapabilitiesEvent.BlockEntities.BUS.addListener(e->{
            if(!e.getObject().getBlockPos().equals(DRAWER) || !(e.getObject() instanceof Container c))return;
            var handler=LazyOptional.of(()->new Drawer(c));
            e.addCapability(Identifier.parse("transferwitness:sided"),new ICapabilityProvider(){
                public <T> LazyOptional<T> getCapability(Capability<T> type,Direction side){return type==ForgeCapabilities.ITEM_HANDLER && side==Direction.WEST?handler.cast():LazyOptional.empty();}
            });
            e.addListener(handler::invalidate);
        });
        RegisterCommandsEvent.BUS.addListener(e->e.getDispatcher().register(Commands.literal("u64machines")
            .then(Commands.literal("seed").executes(c->{run(c.getSource().getLevel(),true,false);return 1;}))
            .then(Commands.literal("move").executes(c->{run(c.getSource().getLevel(),false,true);return 1;}))
            .then(Commands.literal("forward").executes(c->{roundTrip(c.getSource().getLevel(),true);return 1;}))
            .then(Commands.literal("reverse").executes(c->{roundTrip(c.getSource().getLevel(),false);return 1;}))
            .then(Commands.literal("counts").executes(c->{run(c.getSource().getLevel(),false,false);return 1;}))));
    }
    private static void roundTrip(ServerLevel w,boolean forward){
        var cabinetPos=new BlockPos(20,201,10);
        var cabinet=w.getBlockEntity(cabinetPos);
        var neoThroughForge=((ICapabilityProvider)cabinet).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.WEST).resolve().orElseThrow();
        var drawer=w.getBlockEntity(DRAWER);
        var forgeThroughNeo=Capabilities.Item.BLOCK.getCapability(w,DRAWER,w.getBlockState(DRAWER),drawer,Direction.WEST);
        var tool=new ItemStack(Items.DIAMOND_PICKAXE);tool.setDamageValue(17);
        var variant=ItemResource.of(tool);
        if(forward){((Container)drawer).setItem(2,tool.copy());drawer.setChanged();}
        for(boolean commit:new boolean[]{false,true}){
            try(var tx=Transaction.openRoot()){
                if(forward){
                    if(forgeThroughNeo.extract(2,variant,1,tx)!=1 || !neoThroughForge.insertItem(0,tool.copy(),false).isEmpty())
                        throw new AssertionError("Forge to NeoForge declined");
                }else{
                    var extracted=neoThroughForge.extractItem(0,1,false);
                    if(!variant.matches(extracted) || forgeThroughNeo.insert(2,ItemResource.of(extracted),1,tx)!=1)
                        throw new AssertionError("NeoForge to Forge declined");
                }
                if(commit)tx.commit();
            }
            boolean inDrawer=forward!=commit;
            var a=forgeThroughNeo.getResource(2);var b=neoThroughForge.getStackInSlot(0);
            if(inDrawer?(!a.equals(variant) || !b.isEmpty()):(!a.isEmpty() || !variant.matches(b)))
                throw new AssertionError("Component or rollback mismatch forward="+forward+" commit="+commit+" drawer="+a+" cabinet="+b);
        }
        System.out.println("U64_DIRECTION "+(forward?"forge-to-neo":"neo-to-forge")+" damage=17 rollback=true commit=true");
    }
    private static void run(ServerLevel world,boolean seed,boolean move){
        var machine=world.getBlockEntity(MACHINE);var drawer=world.getBlockEntity(DRAWER);
        var slots=Capabilities.Item.BLOCK.getCapability(world,DRAWER,world.getBlockState(DRAWER),drawer,Direction.WEST);
        var out=((ICapabilityProvider)machine).getCapability(ForgeCapabilities.ITEM_HANDLER,Direction.DOWN).resolve().orElseThrow();
        var item=ItemResource.of(Items.EMERALD);
        if(seed){
            try{
                // Seed the author's output buffer. External automated insertion is intentionally rejected.
                var inner=(ItemStacksResourceHandler)machine.getClass().getMethod("getInventory").invoke(machine);
                inner.set(0,item,9);machine.setChanged();
            }catch(ReflectiveOperationException bad){throw new AssertionError(bad);}
            ((Container)drawer).setItem(0,new ItemStack(Items.EMERALD,4));drawer.setChanged();
        }
        if(move){
            if(slots==null || !slots.getClass().getName().endsWith("ItemTransfers$ForgeSlots") ||
                    !out.getClass().getName().endsWith("ItemTransfers$NeoSlots"))throw new AssertionError("Bridge ownership "+slots+" "+out);
            if(out.insertItem(0,new ItemStack(Items.EMERALD),false).isEmpty())throw new AssertionError("Output filter lost");
            int q=out.getStackInSlot(0).getCount(),d=slots.getAmountAsInt(0);
            try(var tx=Transaction.openRoot()){
                if(out.extractItem(0,2,true).getCount()!=2 || out.extractItem(0,2,false).getCount()!=2 ||
                    slots.insert(0,item,2,tx)!=2)throw new AssertionError("nested transfer");
            }
            if(out.getStackInSlot(0).getCount()!=q || slots.getAmountAsInt(0)!=d)throw new AssertionError("rollback");
            try(var tx=Transaction.openRoot()){
                var stack=out.extractItem(0,2,false);
                if(stack.getCount()!=2 || slots.insert(0,ItemResource.of(stack),2,tx)!=2)throw new AssertionError("commit count");
                tx.commit();
            }
        }
        System.out.println("U64_MACHINES quarry="+out.getStackInSlot(0).getCount()+" drawer="+slots.getAmountAsInt(0));
    }
}
