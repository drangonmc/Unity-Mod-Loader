/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.common;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.*;
import java.util.*;
import net.minecraftforge.registries.ForgeRegistries;
public final class ForgeHooks {
    public static int onBlockBreakEvent(net.minecraft.world.level.Level level,net.minecraft.world.level.GameType mode,
            net.minecraft.server.level.ServerPlayer player,BlockPos pos){
        return mc.unity.core.Actions.externalBreakExperience(level,mode,player,pos);
    }
    public static void dropXpForBlock(net.minecraft.world.level.block.state.BlockState state,net.minecraft.server.level.ServerLevel level,
                                      net.minecraft.core.BlockPos pos,ItemStack tool){
        int xp=net.minecraft.world.level.block.UnityBlockExperience.forgeAmount(state,level,pos,tool);
        net.minecraft.world.level.block.UnityBlockExperience.award(state.getBlock(),level,pos,xp);
    }
    public static String getDefaultCreatorModId(ItemStack itemStack) {
        Item item = itemStack.getItem();
        Identifier registryName = ForgeRegistries.ITEMS.getKey(item);
        String modId = registryName == null ? null : registryName.getNamespace();
        if ("minecraft".equals(modId)) {
            if (itemStack.is(Items.ENCHANTED_BOOK)) {
                var enchants = EnchantmentHelper.getEnchantmentsForCrafting(itemStack);
                if (enchants.size() == 1) {
                    var enchant = enchants.keySet().iterator().next();
                    var name = enchant.unwrapKey();
                    if (name.isPresent())
                        return name.get().identifier().getNamespace();
                }
            } else if (itemStack.has(DataComponents.POTION_CONTENTS)) {
                var potion = itemStack.get(DataComponents.POTION_CONTENTS).potion().orElse(null);
                if (potion != null && potion.unwrapKey().isPresent())
                    return potion.unwrapKey().get().identifier().getNamespace();
            } else if (item instanceof SpawnEggItem) {
                var data = item.components().get(DataComponents.ENTITY_DATA);
                if (data != null && data.type() != null) {
                    var Identifier = EntityType.getKey(data.type());
                    if (Identifier != null)
                        return Identifier.getNamespace();
                }
            }
        }
        return modId;
    }
}
