/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.common.crafting.conditions;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;

import java.util.Collection;
import java.util.List;

public class ConditionContext implements ICondition.IContext {
    private final mc.unity.core.ReloadTags snapshot;
    public ConditionContext(List<Registry.PendingTags<?>> pendingTags) {
        snapshot=new mc.unity.core.ReloadTags(pendingTags);
    }
    public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
        return snapshot.values(key,net.minecraft.core.RegistryAccess.EMPTY);
    }
}
