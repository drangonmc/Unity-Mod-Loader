package net.minecraftforge.network;
import net.minecraft.network.protocol.PacketFlow;
public final class NetworkDirection<T extends net.minecraft.network.FriendlyByteBuf> {
    private final PacketFlow flow;
    private NetworkDirection(PacketFlow flow){this.flow=flow;}
    public PacketFlow direction(){return flow;}
    public static final NetworkDirection<net.minecraft.network.RegistryFriendlyByteBuf> PLAY_TO_CLIENT=new NetworkDirection<>(PacketFlow.CLIENTBOUND);
    public static final NetworkDirection<net.minecraft.network.RegistryFriendlyByteBuf> PLAY_TO_SERVER=new NetworkDirection<>(PacketFlow.SERVERBOUND);
}
