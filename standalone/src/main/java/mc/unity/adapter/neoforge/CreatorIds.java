/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package mc.unity.adapter.neoforge;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.*;
public final class CreatorIds {
    public interface Attributes { net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack); }
    public static net.minecraft.world.item.component.ItemAttributeModifiers attributes(ItemStack stack){
        var mods=stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        if(mods.modifiers().isEmpty())mods=((Attributes)stack.getItem()).getDefaultAttributeModifiers(stack);
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.ItemAttributeModifierEvent.class))
            return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ItemAttributeModifierEvent(stack,mods)).build();
        return mods;
    }

}
