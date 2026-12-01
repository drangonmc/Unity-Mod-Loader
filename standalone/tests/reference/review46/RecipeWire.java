package qa.unity46.wire;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import io.netty.channel.ChannelFutureListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.unity46.VanillaListener;
/** Passive observer at the actual connection send boundary. It never changes a packet. */
@Mixin(Connection.class)
public class RecipeWire {
    @Inject(method="send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",at=@At("HEAD"))
    private void observe(Packet<?> packet,ChannelFutureListener listener,boolean flush,CallbackInfo info){
        if(packet instanceof ClientboundCustomPayloadPacket custom && custom.payload().type().id().toString().equals("neoforge:recipe_content")
                && ((Connection)(Object)this).getPacketListener() instanceof ServerGamePacketListenerImpl peer)
            VanillaListener.sent(peer.player.getPlainTextName());
    }
}

