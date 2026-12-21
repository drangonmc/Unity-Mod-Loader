/* Copyright (c) NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common.extensions;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStackTemplate;
public interface ItemInstanceExtension {
    default ItemStackTemplate getCraftingRemainder(){
        ItemInstance self=(ItemInstance)this;
        return ((IItemExtension)self.typeHolder().value()).getCraftingRemainder(self);
    }
}
