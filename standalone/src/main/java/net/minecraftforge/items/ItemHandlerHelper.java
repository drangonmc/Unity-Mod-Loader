/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.items;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.NotNull;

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
    /** giveItemToPlayer without preferred slot */
    public static void giveItemToPlayer(Player player, @NotNull ItemStack stack) {
        giveItemToPlayer(player, stack, -1);
    }

    /**
     * Inserts the given itemstack into the players inventory.
     * If the inventory can't hold it, the item will be dropped in the world at the players position.
     *
     * @param player The player to give the item to
     * @param stack  The itemstack to insert
     */
    public static void giveItemToPlayer(Player player, @NotNull ItemStack stack, int preferredSlot) {
        if (stack.isEmpty()) return;

        IItemHandler inventory = new PlayerMainInvWrapper(player.getInventory());
        Level level = player.level();

        // try adding it into the inventory
        ItemStack remainder = stack;
        // insert into preferred slot first
        if (preferredSlot >= 0 && preferredSlot < inventory.getSlots()) {
            remainder = inventory.insertItem(preferredSlot, stack, false);
        }

        // then into the inventory in general
        if (!remainder.isEmpty()) {
            remainder = insertItemStacked(inventory, remainder, false);
        }

        // play sound if something got picked up
        if (remainder.isEmpty() || remainder.getCount() != stack.getCount()) {
            level.playSound(null, player.getX(), player.getY() + 0.5, player.getZ(),
                    SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2F, ((level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.7F + 1.0F) * 2.0F);
        }

        // drop remaining itemstack into the level
        if (!remainder.isEmpty() && !level.isClientSide()) {
            ItemEntity entityitem = new ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(), remainder);
            entityitem.setPickUpDelay(40);
            entityitem.setDeltaMovement(entityitem.getDeltaMovement().multiply(0, 1, 0));

            level.addFreshEntity(entityitem);
        }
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
