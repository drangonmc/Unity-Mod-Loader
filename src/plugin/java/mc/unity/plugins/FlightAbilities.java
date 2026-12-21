package mc.unity.plugins;

import net.minecraft.server.level.ServerPlayer;

final class FlightAbilities {
    void set(ServerPlayer player, boolean allow, boolean value) {
        var abilities=player.getAbilities();
        if (allow) {
            abilities.mayfly=value;
            if (!value) abilities.flying=false;
        } else {
            if (value && !abilities.mayfly) throw new IllegalArgumentException("Flight is not enabled");
            abilities.flying=value;
        }
        player.onUpdateAbilities();
    }
}
