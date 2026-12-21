package net.minecraftforge.common.extensions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
public interface IForgeItemStack extends mc.unity.adapter.common.ItemUseExtensions.StackUse {
    default int damageItem(int amount,net.minecraft.server.level.ServerLevel level,net.minecraft.server.level.ServerPlayer player,boolean canBreak,java.util.function.Consumer<net.minecraft.world.item.Item> onBroken){
        var stack=(ItemStack)(Object)this;
        return ((IForgeItem)stack.getItem()).damageItem(stack,amount,level,player,canBreak,onBroken);
    }
    default int getBurnTime(RecipeType<?> recipe){
        var stack=(ItemStack)(Object)this;
        return ((IForgeItem)stack.getItem()).getBurnTime(stack,recipe);
    }
}
