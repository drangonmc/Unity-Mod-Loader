package net.minecraftforge.items;
import net.minecraft.world.item.ItemStack;

public class ItemHandlerHelper {
    public static boolean canItemStacksStack(ItemStack a,ItemStack b){
        return !a.isEmpty() && !b.isEmpty() && ItemStack.isSameItemSameComponents(a,b);
    }
    public static ItemStack copyStackWithSize(ItemStack stack,int size){return size<=0?ItemStack.EMPTY:stack.copyWithCount(size);}
    public static ItemStack insertItem(IItemHandler handler,ItemStack stack,boolean simulate){
        if(handler==null || stack.isEmpty())return stack;
        for(int slot=0;slot<handler.getSlots() && !stack.isEmpty();slot++)stack=handler.insertItem(slot,stack,simulate);
        return stack;
    }
    public static ItemStack insertItemStacked(IItemHandler handler,ItemStack stack,boolean simulate){
        if(handler==null || stack.isEmpty() || !stack.isStackable())return insertItem(handler,stack,simulate);
        int slots=handler.getSlots();
        for(int i=0;i<slots && !stack.isEmpty();i++)
            if(canItemStacksStack(handler.getStackInSlot(i),stack))stack=handler.insertItem(i,stack,simulate);
        for(int i=0;i<slots && !stack.isEmpty();i++)
            if(handler.getStackInSlot(i).isEmpty())stack=handler.insertItem(i,stack,simulate);
        return stack;
    }
    public static int calcRedstoneFromInventory(IItemHandler handler){
        if(handler==null)return 0;
        int slots=handler.getSlots();float fullness=0;boolean any=false;
        for(int i=0;i<slots;i++){
            var stack=handler.getStackInSlot(i);
            if(!stack.isEmpty()){any=true;fullness+=(float)stack.getCount()/Math.min(handler.getSlotLimit(i),stack.getMaxStackSize());}
        }
        return any?(int)Math.floor(14*fullness/slots)+1:0;
    }
}
