/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.*;
import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

public final class CommonHooks {
    public static BreakBlockEvent fireBlockBreak(Level level, GameType gameType, Player player, BlockPos pos, BlockState state) {
        ItemStack stack=player.getMainHandItem();
        boolean hardDenied=player.blockActionRestricted(level,pos,gameType)
            || state.getBlock() instanceof GameMasterBlock && !player.canUseGameMasterBlocks();
        boolean denied=hardDenied || !stack.isEmpty() && !stack.canDestroyBlock(state,level,pos,player);
        var event=new BreakBlockEvent(level,pos,state,player);
        event.setCanceled(denied);
        if (level instanceof net.minecraft.server.level.ServerLevel && mc.unity.core.Actions.active(mc.unity.core.Actions.Kind.BREAK)) {
            event.setCanceled(mc.unity.core.Actions.externalBreak(level,pos,state,player,denied,hardDenied,event));
        } else {
            NeoForge.EVENT_BUS.post(event);
        }

        // Complete Fabric dispatches vanilla breaks from its own mixin. Explicit secondary breaks never reach it.
        if (level instanceof net.minecraft.server.level.ServerLevel && !event.isCanceled() && mc.unity.adapter.fabric.LoaderView.upstream()) {
            var before=net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker();
            if (!before.beforeBlockBreak(level,player,pos,state,level.getBlockEntity(pos))) event.setCanceled(true);
        }
        // If the event is canceled on the server, let the client know the block still exists
        if (event.isCanceled() && event.shouldNotifyClient() && player instanceof ServerPlayer sp && sp.level() == level && sp.connection != null) {
            sp.connection.send(new ClientboundBlockUpdatePacket(pos, state));
        }

        return event;
    }
    public static String getDefaultCreatorModId(HolderLookup.Provider registries, ItemStack itemStack) {
        Item item = itemStack.getItem();
        Identifier registryName = BuiltInRegistries.ITEM.getKey(item);
        String modId = registryName == null ? null : registryName.getNamespace();
        if ("minecraft".equals(modId)) {
            if (itemStack.has(DataComponents.STORED_ENCHANTMENTS)) {
                Set<Holder<Enchantment>> enchantments = itemStack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).keySet();
                if (enchantments.size() == 1) {
                    Holder<Enchantment> enchantmentHolder = enchantments.iterator().next();
                    Optional<ResourceKey<Enchantment>> key = enchantmentHolder.unwrapKey();
                    if (key.isPresent()) {
                        return key.get().identifier().getNamespace();
                    }
                }
            } else if (item instanceof PotionItem || item instanceof TippedArrowItem) {
                PotionContents potionContents = itemStack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                Optional<Holder<Potion>> potionType = potionContents.potion();
                Optional<ResourceKey<Potion>> key = potionType.flatMap(Holder::unwrapKey);
                if (key.isPresent()) {
                    return key.get().identifier().getNamespace();
                }
            } else if (item instanceof SpawnEggItem spawnEggItem) {
                Optional<ResourceKey<EntityType<?>>> key = BuiltInRegistries.ENTITY_TYPE.getResourceKey(spawnEggItem.getType(itemStack));
                if (key.isPresent()) {
                    return key.get().identifier().getNamespace();
                }
            }
        }
        return modId;
    }
}
