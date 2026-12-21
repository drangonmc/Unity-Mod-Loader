package net.minecraftforge.network;
import java.util.function.*;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
public final class PacketDistributor<T> {
    public static final PacketDistributor<Void> SERVER = new PacketDistributor<>(
        PacketFlow.SERVERBOUND, unused -> mc.unity.core.PlayNetwork::sendToServer, true);
    public static final PacketDistributor<ServerPlayer> PLAYER = new PacketDistributor<>(PacketFlow.CLIENTBOUND,
        player -> payload -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload), false);
    public static final PacketDistributor<Void> ALL = new PacketDistributor<>(PacketFlow.CLIENTBOUND,
        unused -> net.neoforged.neoforge.network.PacketDistributor::sendToAllPlayers, true);
    public static final PacketDistributor<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> DIMENSION =
        new PacketDistributor<>(PacketFlow.CLIENTBOUND, key -> payload -> {
            var level=mc.unity.adapter.forge.GameEvents.server().getLevel(key);
            if(level!=null)net.neoforged.neoforge.network.PacketDistributor.sendToPlayersInDimension(level,payload);
        },false);
    public static final PacketDistributor<net.minecraft.world.entity.Entity> TRACKING_ENTITY =
        new PacketDistributor<>(PacketFlow.CLIENTBOUND, entity -> payload ->
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(entity,payload),false);
    public static final PacketDistributor<java.util.List<net.minecraft.network.Connection>> NMLIST =
        new PacketDistributor<>(PacketFlow.CLIENTBOUND, connections -> payload -> {
            for(var connection:java.util.List.copyOf(connections)){
                if(!connection.isConnected())continue;
                if(mc.unity.core.PlayNetwork.optionalClientbound(payload) &&
                   !mc.unity.core.PlayNetwork.hasChannel(connection,payload.type()))continue;
                connection.send(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload));
            }
        },false);
    public static final PacketDistributor<LevelChunk> TRACKING_CHUNK =
        new PacketDistributor<>(PacketFlow.CLIENTBOUND,
            chunk -> payload -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(
                (ServerLevel)chunk.getLevel(), chunk.getPos(), payload), false);
    public static final PacketDistributor<net.minecraft.world.entity.Entity> TRACKING_ENTITY_AND_SELF =
        new PacketDistributor<>(PacketFlow.CLIENTBOUND,
            entity -> payload -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                entity, payload), false);
    public record TargetPoint(ServerPlayer excluded, double x, double y, double z, double r2,
                              net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim) {
        public TargetPoint(double x,double y,double z,double radius,
                           net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim) {
            this(null,x,y,z,radius,dim);
        }
    }
    public static final PacketDistributor<TargetPoint> NEAR = new PacketDistributor<>(PacketFlow.CLIENTBOUND,
        point -> payload -> {
            var level=mc.unity.adapter.forge.GameEvents.server().getLevel(point.dim());
            if(level!=null)net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(
                level,point.excluded(),point.x(),point.y(),point.z(),point.r2(),payload);
        },false);
    private final PacketFlow flow;
    private final Function<T, Consumer<CustomPacketPayload>> target;
    private final boolean noArg;
    private PacketDistributor(
        PacketFlow flow, Function<T, Consumer<CustomPacketPayload>> target, boolean noArg) {
        this.flow = flow;
        this.target = target;
        this.noArg = noArg;
    }
    public record PacketTarget(PacketFlow flow, Consumer<CustomPacketPayload> consumer) {
        void send(CustomPacketPayload payload) {
            consumer.accept(payload);
        }
    }
    public PacketTarget with(T input) {
        if (!noArg)
            java.util.Objects.requireNonNull(input);
        return new PacketTarget(flow, target.apply(input));
    }
    public PacketTarget noArg() {
        if (!noArg)
            throw new IllegalArgumentException("This distributor requires a target");
        return with(null);
    }
}
