package net.neoforged.neoforge.common.conditions;
import com.mojang.serialization.MapCodec;
public interface ICondition {
    interface IContext {
        <T> boolean isTagLoaded(net.minecraft.tags.TagKey<T> key);
        <T> java.util.Collection<net.minecraft.core.Holder<T>> getTag(net.minecraft.tags.TagKey<T> key);
        default net.minecraft.world.flag.FeatureFlagSet enabledFeatures(){
            var server=mc.unity.runtime.ServerHooks.currentServer();
            return server==null?net.minecraft.world.flag.FeatureFlags.VANILLA_SET:server.getWorldData().enabledFeatures();
        }
        default net.minecraft.core.RegistryAccess registryAccess(){return net.minecraft.core.RegistryAccess.EMPTY;}
    }
    boolean test(IContext context);
    MapCodec<? extends ICondition> codec();
}
