package mc.unity.adapter.fabric;
import java.util.*;
import java.util.stream.Stream;


import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
public record LightRecipeView(RecipeMap map) implements SynchronizedRecipes {
        public <I extends RecipeInput,T extends Recipe<I>> Stream<RecipeHolder<T>> getAllMatches(RecipeType<T> t,I i,Level l){return map.getRecipesFor(t,i,l);}
        public <I extends RecipeInput,T extends Recipe<I>> Collection<RecipeHolder<T>> getAllOfType(RecipeType<T> t){return map.byType(t);}
        public RecipeHolder<?> get(ResourceKey<Recipe<?>> key){return map.byKey(key);}
        public Collection<RecipeHolder<?>> recipes(){return map.values();}
    }
