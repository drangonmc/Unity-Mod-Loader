/*
 * Portions copyright Forge Development LLC and NeoForged contributors.
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.neoforged.neoforge.client.event;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
public abstract class ClientPlayerNetworkEvent extends net.neoforged.bus.api.Event{
    private final MultiPlayerGameMode mode; private final LocalPlayer player; private final Connection connection;
    protected ClientPlayerNetworkEvent(MultiPlayerGameMode mode,LocalPlayer player,Connection connection){this.mode=mode;this.player=player;this.connection=connection;}
    public MultiPlayerGameMode getMultiPlayerGameMode(){return mode;}public LocalPlayer getPlayer(){return player;}public Connection getConnection(){return connection;}
    public static class LoggingIn extends ClientPlayerNetworkEvent {public LoggingIn(MultiPlayerGameMode mode,LocalPlayer p,Connection c){super(mode,p,c);}}
    public static class LoggingOut extends ClientPlayerNetworkEvent {public LoggingOut(MultiPlayerGameMode mode,LocalPlayer p,Connection c){super(mode,p,c);}}
public static class Clone extends ClientPlayerNetworkEvent {
        private final LocalPlayer oldPlayer;

        @ApiStatus.Internal
        public Clone(final MultiPlayerGameMode pc, final LocalPlayer oldPlayer, final LocalPlayer newPlayer, final Connection networkManager) {
            super(pc, newPlayer, networkManager);
            this.oldPlayer = oldPlayer;
        }

        /**
         * {@return the previous player instance}
         */
        public LocalPlayer getOldPlayer() {
            return oldPlayer;
        }

        /**
         * {@return the newly created player instance}
         */
        public LocalPlayer getNewPlayer() {
            return super.getPlayer();
        }

        /**
         * {@return the newly created player instance}
         *
         * @see #getNewPlayer()
         */
        @Override
        public LocalPlayer getPlayer() {
            return super.getPlayer();
        }
    }
}
