/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.conditions;

import java.util.Collection;
import mc.unity.core.ReloadTags;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlagSet;

public class ConditionContext implements ICondition.IContext {
    private final ReloadTags pendingContents;
    private final FeatureFlagSet enabledFeatures;
    private final RegistryAccess registryAccess;
    private final HolderGetter.Provider registries;

    /// @deprecated Use [#ConditionContext(List, RegistryAccess, HolderGetter.Provider, FeatureFlagSet)] instead
    @Deprecated(forRemoval = true, since = "26.2")
    public ConditionContext(List<Registry.PendingTags<?>> pendingTags, RegistryAccess registryAccess, FeatureFlagSet enabledFeatures) {
        this(pendingTags, registryAccess, registryAccess, enabledFeatures);
    }

    public ConditionContext(List<Registry.PendingTags<?>> pendingTags, RegistryOps.RegistryInfoLookup context, FeatureFlagSet enabledFeatures) {
        HolderGetter.Provider registries = new HolderGetter.Provider() {
            @Override
            public <T> Optional<? extends HolderGetter<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                Optional<RegistryOps.RegistryInfo<T>> lookup = context.lookup(key);
                return lookup.map(RegistryOps.RegistryInfo::getter);
            }
        };
        this(pendingTags, RegistryAccess.EMPTY, registries, enabledFeatures);
    }

    public ConditionContext(List<Registry.PendingTags<?>> pendingTags, RegistryAccess registryAccess, HolderGetter.Provider registries, FeatureFlagSet enabledFeatures) {
        this.pendingContents = new ReloadTags(pendingTags);
        this.registryAccess = registryAccess;
        this.registries = registries;
        this.enabledFeatures = enabledFeatures;
    }

    public void clear() {
        this.pendingContents.clear();
    }

    @Override
    public <T> boolean isTagLoaded(TagKey<T> key) {
        return pendingContents.contains(key, registries);
    }

    @Override
    public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
        return pendingContents.values(key, registries);
    }

    @Override
    public HolderGetter.Provider registries() {
        return registries;
    }

    @Override
    public RegistryAccess registryAccess() {
        return registryAccess;
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return enabledFeatures;
    }
}
