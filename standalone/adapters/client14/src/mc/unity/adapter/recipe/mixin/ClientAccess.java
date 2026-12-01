package mc.unity.adapter.recipe.mixin;
@org.spongepowered.asm.mixin.Mixin(net.minecraft.client.multiplayer.ClientRecipeContainer.class)
public abstract class ClientAccess implements net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess {
    public net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes getSynchronizedRecipes(){
        return mc.unity.client.LightRecipeClient.current(this);
    }
}
