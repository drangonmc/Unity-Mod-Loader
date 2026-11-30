package org.bukkit.craftbukkit;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import mc.unity.runtime.ServerHooks;

/** Registry context for plugins decoding or encoding native item components. */
public final class CraftRegistry {
    private CraftRegistry() {}
    public static RegistryAccess getMinecraftRegistry() {
        var server = ServerHooks.currentServer();
        if (server == null) throw new IllegalStateException("No active server registry");
        return server.registryAccess();
    }
    public static <T> Registry<T> getMinecraftRegistry(ResourceKey<? extends Registry<T>> key) {
        return getMinecraftRegistry().lookupOrThrow(key);
    }
}
