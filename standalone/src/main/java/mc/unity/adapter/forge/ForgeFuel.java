package mc.unity.adapter.forge;

import mc.unity.adapter.Entry;
import mc.unity.runtime.Platforms;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraftforge.common.extensions.IForgeItem;
import net.minecraftforge.common.extensions.IForgeItemStack;
import net.minecraftforge.event.ForgeEventFactory;

public final class ForgeFuel {
    public interface Values {
        int burnDuration(ItemStack stack,RecipeType<?> recipe);
        int unityBaseDuration(ItemStack stack);
    }
    // NeoForge's released override has a third FuelValues parameter. Methods with the old
    // two-argument signature occur in NeoForge author JARs even when native NeoForge ignores them.
    private static final ClassValue<Boolean> FORGE_OVERRIDE=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{
                Class<?> owner=type.getMethod("getBurnTime",ItemStack.class,RecipeType.class).getDeclaringClass();
                return owner!=IForgeItem.class && Platforms.ownerKind(owner)!=Entry.Kind.NEOFORGE;
            }catch(NoSuchMethodException failure){throw new IllegalStateException("Missing Forge fuel extension",failure);}
        }
    };
    public static int duration(FuelValues fuels,ItemStack stack,RecipeType<?> recipe){
        if(stack.isEmpty())return 0;
        int value=FORGE_OVERRIDE.get(stack.getItem().getClass())?((IForgeItemStack)(Object)stack).getBurnTime(recipe):-1;
        if(value==-1){
            var fuel=(net.neoforged.neoforge.registries.datamaps.builtin.FurnaceFuel)mc.unity.adapter.neoforge.DataMaps.holder(
                stack.typeHolder(),net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FURNACE_FUELS);
            value=fuel!=null?fuel.burnTime():((Values)fuels).unityBaseDuration(stack);
        }
        return ForgeEventFactory.getItemBurnTime(stack,value,recipe);
    }
    public static boolean menuFuel(FuelValues fuels,ItemStack stack,RecipeBookType book){
        RecipeType<?> recipe=switch(book){
            case FURNACE -> RecipeType.SMELTING;
            case SMOKER -> RecipeType.SMOKING;
            case BLAST_FURNACE -> RecipeType.BLASTING;
            default -> null;
        };
        return ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack).getBurnTime(recipe,fuels)>0;
    }
}
