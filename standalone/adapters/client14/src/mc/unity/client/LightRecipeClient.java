package mc.unity.client;
import java.util.*;
import mc.unity.adapter.fabric.LightRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.world.item.crafting.*;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
public final class LightRecipeClient {
    private static final Map<Connection,List<RecipeHolder<?>>> staging=new WeakHashMap<>();
    private static final Map<Connection,SynchronizedRecipes> complete=new WeakHashMap<>();
    private static final Object lock=new Object();

    public static SynchronizedRecipes current(Object source){
        var listener=Minecraft.getInstance().getConnection();
        var empty=net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess.EMPTY;
        if(listener==null || listener.recipes()!=source)return empty;
        synchronized(lock){return complete.getOrDefault(listener.getConnection(),empty);}
    }
    public static void accept(Connection peer,boolean first,boolean last,List<RecipeHolder<?>> recipes){
        var mc=Minecraft.getInstance();
        if(!mc.isSameThread()){
            var batch=List.copyOf(recipes);
            mc.execute(()->accept(peer,first,last,batch));
            return;
        }
        var listener=mc.getConnection();
        if(listener==null || listener.getConnection()!=peer)return;
        List<RecipeHolder<?>> batch;
        synchronized(lock){
            if(first)staging.put(peer,new ArrayList<>());
            batch=staging.get(peer);
            if(batch==null || recipes.size()>LightRecipes.LIMIT-batch.size()){
                staging.remove(peer);
                throw new IllegalArgumentException("Invalid recipe snapshot");
            }
            batch.addAll(recipes);
            if(!last)return;
            staging.remove(peer);
        }
        var snapshot=new mc.unity.adapter.fabric.LightRecipeView(RecipeMap.create(batch));
        synchronized(lock){complete.put(peer,snapshot);}
        ClientRecipeSynchronizedEvent.EVENT.invoker().onRecipesSynchronized(mc,snapshot);
    }
}
