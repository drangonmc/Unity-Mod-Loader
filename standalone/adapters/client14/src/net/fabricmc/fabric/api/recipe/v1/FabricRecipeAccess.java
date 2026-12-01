package net.fabricmc.fabric.api.recipe.v1;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
public interface FabricRecipeAccess {
    SynchronizedRecipes EMPTY=new mc.unity.adapter.fabric.LightRecipeView(net.minecraft.world.item.crafting.RecipeMap.EMPTY);
    default SynchronizedRecipes getSynchronizedRecipes(){return EMPTY;}
}
