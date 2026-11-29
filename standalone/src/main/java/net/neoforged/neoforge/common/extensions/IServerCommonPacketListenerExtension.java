package net.neoforged.neoforge.common.extensions;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
public interface IServerCommonPacketListenerExtension extends ICommonPacketListener {
    default void send(CustomPacketPayload payload,ChannelFutureListener callback){
        if(this instanceof mc.unity.core.ConfigurationNetwork.Peer peer)mc.unity.core.ConfigurationNetwork.send(peer,payload,callback);
        else getConnection().send(new ClientboundCustomPayloadPacket(payload),callback);
    }
}
