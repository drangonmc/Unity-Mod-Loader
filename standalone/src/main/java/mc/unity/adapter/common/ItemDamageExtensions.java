package mc.unity.adapter.common;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.extensions.IForgeItemStack;
import net.neoforged.neoforge.common.extensions.IItemExtension;

public final class ItemDamageExtensions {
    private record EquippedOwner(LivingEntity entity,Consumer<Item> delegate) implements Consumer<Item>{
        @Override public void accept(Item item){delegate.accept(item);}
    }
    private static final Consumer<Item> IGNORE_BREAK=item->{};
    public static Consumer<Item> withOwner(Consumer<Item> callback,LivingEntity owner){
        return owner==null || owner instanceof ServerPlayer?callback:new EquippedOwner(owner,callback);
    }
    public static int nonBreaking(ItemStack stack,int amount,Player player){
        if(!(player instanceof ServerPlayer server) || !stack.isDamageableItem() || player.hasInfiniteMaterials())return amount;
        return ((IForgeItemStack)(Object)stack).damageItem(amount,server.level(),server,false,IGNORE_BREAK);
    }
    public static int breaking(ItemStack stack,int amount,ServerLevel level,ServerPlayer player,Consumer<Item> callback){
        LivingEntity owner=player;
        if(callback instanceof EquippedOwner equipped){owner=equipped.entity;callback=equipped.delegate;}
        amount=((IItemExtension)stack.getItem()).damageItem(stack,amount,owner,callback);
        if(!stack.isDamageableItem() || owner!=null && owner.hasInfiniteMaterials())return 0;
        return ((IForgeItemStack)(Object)stack).damageItem(amount,level,player,true,callback);
    }
    public static void hurt(ItemStack stack,int amount,ServerLevel level,LivingEntity owner,Consumer<Item> callback){
        stack.hurtAndBreak(amount,level,owner instanceof ServerPlayer p?p:null,withOwner(callback,owner));
    }
}
