package mc.unity.client;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
public final class LightRecipeClient {
    private static final Map<Connection,List<RecipeHolder<?>>> staging=new WeakHashMap<>();
    private static final Map<Connection,SynchronizedRecipes> complete=new WeakHashMap<>();
    public static SynchronizedRecipes current(Object source){
        var listener=Minecraft.getInstance().getConnection();
        return listener!=null && listener.recipes()==source?complete.getOrDefault(listener.getConnection(),net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess.EMPTY):net.fabricmc.fabric.api.recipe.v1.FabricRecipeAccess.EMPTY;
    }
    public static void accept(Connection peer,boolean first,boolean last,List<RecipeHolder<?>> recipes){
        var mc=Minecraft.getInstance();if(mc.getConnection()==null || mc.getConnection().getConnection()!=peer)return;
        if(first)staging.put(peer,new ArrayList<>());
        var list=staging.get(peer);
        if(list==null || list.size()+recipes.size()>65536)throw new IllegalArgumentException("Invalid recipe snapshot");
        list.addAll(recipes);
        if(last){staging.remove(peer);var snapshot=new mc.unity.adapter.fabric.LightRecipeView(RecipeMap.create(list));complete.put(peer,snapshot);ClientRecipeSynchronizedEvent.EVENT.invoker().onRecipesSynchronized(mc,snapshot);}
    }
}
