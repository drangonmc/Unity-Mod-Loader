/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.event.entity.player;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * This event will fire when the player is opped or deopped.
 * <p>
 * This event is cancelable which will stop the op or deop from happening.
 * @param getNewLevel The new permission level.
 * @param getOldLevel The old permission level.
 */
@NullMarked
public record PermissionsChangedEvent(ServerPlayer getEntity,  LevelBasedPermissionSet getNewLevel,  LevelBasedPermissionSet getOldLevel)
        implements Cancellable, PlayerEvent, RecordEvent {
    public static boolean changing(net.minecraft.server.players.PlayerList list,net.minecraft.server.players.NameAndId profile,java.util.Optional<LevelBasedPermissionSet> requested,boolean grant){
        if(!BUS.hasListeners())return false;
        var player=list.getPlayer(profile.id());if(player==null)return false;
        var old=list.getServer().getProfilePermissions(profile);
        var update=grant?requested.orElseGet(list.getServer()::operatorUserPermissions):null;
        return update!=old && BUS.post(new PermissionsChangedEvent(player,update,old));
    }
    public static final CancellableEventBus<PermissionsChangedEvent> BUS = CancellableEventBus.create(PermissionsChangedEvent.class);
}
