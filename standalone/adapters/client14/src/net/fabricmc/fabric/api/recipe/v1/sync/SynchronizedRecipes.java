package net.fabricmc.fabric.api.recipe.v1.sync;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
public interface SynchronizedRecipes {
    <I extends RecipeInput,T extends Recipe<I>> Stream<RecipeHolder<T>> getAllMatches(RecipeType<T> type,I input,Level world);
    <I extends RecipeInput,T extends Recipe<I>> Collection<RecipeHolder<T>> getAllOfType(RecipeType<T> type);
    default <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> getFirstMatch(RecipeType<T> t,I i,Level l,ResourceKey<Recipe<?>> k){
        var cached=k==null?null:get(t,k);
        return cached!=null && cached.value().matches(i,l)?Optional.of(cached):getFirstMatch(t,i,l);
    }
    default <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> getFirstMatch(RecipeType<T> t,I i,Level l,RecipeHolder<T> cached){
        return getFirstMatch(t,i,l,cached==null?null:cached.id());
    }
    default <I extends RecipeInput,T extends Recipe<I>> Optional<RecipeHolder<T>> getFirstMatch(RecipeType<T> t,I i,Level l){return getAllMatches(t,i,l).findFirst();}
    RecipeHolder<?> get(ResourceKey<Recipe<?>> key);
    @SuppressWarnings("unchecked")
    default <T extends Recipe<?>> RecipeHolder<T> get(RecipeType<T> t,ResourceKey<Recipe<?>> key){
        var recipe=get(key);return recipe!=null && recipe.value().getType()==t?(RecipeHolder<T>)recipe:null;
    }
    Collection<RecipeHolder<?>> recipes();
}
