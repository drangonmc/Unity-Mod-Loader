package net.fabricmc.fabric.api.recipe.v1.sync;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeSerializer;
public final class RecipeSynchronization {
    private RecipeSynchronization(){}
    public static final Identifier RECIPE_SYNC_EVENT_PHASE=Identifier.fromNamespaceAndPath("fabric","recipe_sync");
    public static void synchronizeRecipeSerializer(RecipeSerializer<?> serializer){
        mc.unity.adapter.fabric.LightRecipes.register(serializer);
    }
}
