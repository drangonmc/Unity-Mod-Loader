package mc.unity.adapter.neoforge;

import java.util.*;
import java.util.function.Predicate;
import mc.unity.core.WorldRegistries;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.random.*;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.world.*;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class NeoBiomes {
    public interface Access {ModifiableBiomeInfo modifiableBiomeInfo();}
    public interface FeatureIndex {void refreshFeaturesPerStep();}
    public interface RegistrationInfos<T>{Map<net.minecraft.resources.ResourceKey<T>,RegistrationInfo> unityRegistrationInfos();}
    public interface WeightAccess<E>{
        List<Weighted<E>> unityWeights();
        @SuppressWarnings("unchecked")
        private WeightedList.Builder<E> builder(){return (WeightedList.Builder<E>)this;}
        default WeightedList.Builder<E> add(Weighted<E> entry){unityWeights().add(entry);return builder();}
        default WeightedList.Builder<E> addAll(WeightedList<E> list){return addAll(list.unwrap());}
        default WeightedList.Builder<E> addAll(Collection<Weighted<E>> list){unityWeights().addAll(list);return builder();}
        default WeightedList.Builder<E> remove(Weighted<E> entry){unityWeights().remove(entry);return builder();}
        default WeightedList.Builder<E> remove(E value){return removeIf(e->e.value().equals(value));}
        default WeightedList.Builder<E> removeIf(Predicate<Weighted<E>> filter){unityWeights().removeIf(filter);return builder();}
        default List<Weighted<E>> getList(){return Collections.unmodifiableList(unityWeights());}
    }
    public static void install(){
        net.neoforged.neoforge.common.NeoForgeMod.initializeBiomeCodecs();
        WorldRegistries.add(NeoForgeRegistries.Keys.BIOME_MODIFIERS,new com.mojang.serialization.Codec<BiomeModifier>(){
            public <T> com.mojang.serialization.DataResult<com.mojang.datafixers.util.Pair<BiomeModifier,T>> decode(com.mojang.serialization.DynamicOps<T> ops,T input){
                for(String key:List.of("conditions","neoforge:conditions","forge:conditions"))
                    if(ops.get(input,key).result().isPresent())return com.mojang.serialization.DataResult.error(()->"Conditional biome modifier decoding is unavailable for "+key);
                return BiomeModifier.DIRECT_CODEC.decode(ops,input);
            }
            public <T> com.mojang.serialization.DataResult<T> encode(BiomeModifier value,com.mojang.serialization.DynamicOps<T> ops,T prefix){
                return BiomeModifier.DIRECT_CODEC.encode(value,ops,prefix);
            }
        },null,false);
    }
    @SuppressWarnings("unchecked")
    static void apply(MinecraftServer server){
        var access=server.registryAccess();
        var registry=access.lookup(NeoForgeRegistries.Keys.BIOME_MODIFIERS);
        if(registry.isEmpty() || registry.get().size()==0)return;
        var modifiers=registry.get().listElements().map(Holder::value).toList();
        var biomes=access.lookupOrThrow(Registries.BIOME);
        for(var holder:biomes.listElements().toList()){
            var state=((Access)(Object)holder.value()).modifiableBiomeInfo();
            if(state.applyBiomeModifiers(holder,modifiers,access)){
                biomes.registrationInfo(holder.key()).ifPresent(info->((RegistrationInfos<Biome>)biomes).unityRegistrationInfos()
                    .put(holder.key(),new RegistrationInfo(Optional.empty(),info.lifecycle())));
            }
        }
        access.lookupOrThrow(Registries.LEVEL_STEM).forEach(stem->((FeatureIndex)stem.generator()).refreshFeaturesPerStep());
    }
    private NeoBiomes(){}
}
