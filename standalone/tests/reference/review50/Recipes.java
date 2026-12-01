package qa.unity50.fabric;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeType;

public class Recipes implements ModInitializer {
    public void onInitialize(){
        var container=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("fabric-recipe-api-v1").orElseThrow();
        if(!container.getMetadata().getVersion().getFriendlyString().equals("9.0.22+11e1c9a39e"))throw new AssertionError("Unexpected recipe module version");
        var serializer=net.minecraft.world.item.crafting.SmeltingRecipe.SERIALIZER;
        if(serializer==null)throw new AssertionError("Missing furnace serializer");
        RecipeSynchronization.synchronizeRecipeSerializer(serializer);
    }
    public static class Client implements ClientModInitializer {
        public void onInitializeClient(){
            ClientRecipeSynchronizedEvent.EVENT.register((mc,recipes)->{
                var smelting=recipes.getAllOfType(RecipeType.SMELTING);
                var access=(net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess)mc.getConnection().recipes();
                if(access.getSynchronizedRecipes().getAllOfType(RecipeType.SMELTING).size()!=smelting.size())throw new AssertionError("Recipe access diverges from callback");
                if(smelting.isEmpty())throw new AssertionError("Missing synchronized smelting recipes");
                System.out.println("U50 FABRIC SMELTING "+smelting.size());
            });
        }
    }
}
