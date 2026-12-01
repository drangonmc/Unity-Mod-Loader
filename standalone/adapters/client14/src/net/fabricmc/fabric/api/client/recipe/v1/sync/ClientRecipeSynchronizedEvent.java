package net.fabricmc.fabric.api.client.recipe.v1.sync;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
import net.minecraft.client.Minecraft;
public interface ClientRecipeSynchronizedEvent {
    Event<ClientRecipeSynchronizedEvent> EVENT=new mc.unity.adapter.fabric.SessionEvent<>(ClientRecipeSynchronizedEvent.class,listeners->(mc,recipes)->{
        for(var listener:listeners)listener.onRecipesSynchronized(mc,recipes);
    });
    void onRecipesSynchronized(Minecraft mc,SynchronizedRecipes recipes);
}
