package net.fabricmc.fabric.api.networking.v1;

import java.util.Collection;
import java.util.Collections;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

public final class PlayerLookup {
    private PlayerLookup() {}

    public static Collection<ServerPlayer> all(MinecraftServer server) {
        var list = Objects.requireNonNull(server, "The server cannot be null").getPlayerList();
        return list == null ? Collections.emptyList() : Collections.unmodifiableCollection(list.getPlayers());
    }

    public static Collection<ServerPlayer> level(ServerLevel level) {
        Objects.requireNonNull(level, "The level cannot be null");
        return Collections.unmodifiableCollection(level.players());
    }

    public static Collection<ServerPlayer> tracking(ServerLevel level, ChunkPos pos) {
        Objects.requireNonNull(level, "The level cannot be null");
        Objects.requireNonNull(pos, "The chunk pos cannot be null");
        return level.getChunkSource().chunkMap.getPlayers(pos, false);
    }

    public static Collection<ServerPlayer> tracking(Entity entity) {
        Objects.requireNonNull(entity, "Entity cannot be null");
        if (!(entity.level() instanceof ServerLevel))
            throw new IllegalArgumentException("Only supported on server levels!");
        return Set.copyOf(mc.unity.runtime.EntityPresentation.tracking(entity));
    }

    public static Collection<ServerPlayer> tracking(BlockEntity tile) {
        Objects.requireNonNull(tile, "BlockEntity cannot be null");
        if (!(tile.getLevel() instanceof ServerLevel server))
            throw new IllegalArgumentException("Only supported on server levels!");
        return tracking(server, tile.getBlockPos());
    }

    public static Collection<ServerPlayer> tracking(ServerLevel level, BlockPos pos) {
        Objects.requireNonNull(pos, "BlockPos cannot be null");
        return tracking(level, ChunkPos.containing(pos));
    }

    public static Collection<ServerPlayer> around(ServerLevel level, Vec3 pos, double radius) {
        double squared = radius * radius;
        return level(level).stream().filter(p -> p.distanceToSqr(pos) <= squared).collect(Collectors.toList());
    }

    public static Collection<ServerPlayer> around(ServerLevel level, Vec3i pos, double radius) {
        double squared = radius * radius;
        return level(level).stream()
            .filter(p -> p.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) <= squared)
            .collect(Collectors.toList());
    }
}
