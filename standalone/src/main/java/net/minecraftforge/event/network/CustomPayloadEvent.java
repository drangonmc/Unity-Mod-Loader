package net.minecraftforge.event.network;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.FriendlyByteBuf;
import mc.unity.core.PlayNetwork;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
public record CustomPayloadEvent(net.minecraft.resources.Identifier getChannel,Object getPayloadObject,FriendlyByteBuf getPayload,Context getSource,int getLoginIndex)
    implements net.minecraftforge.eventbus.api.event.RecordEvent {
    public CustomPayloadEvent(net.minecraft.resources.Identifier channel,Object source,Context context,int login){this(channel,source,null,context,login);}

    public static final class Context {
        private final PlayNetwork.Context ctx;
        private boolean handled;
        public Context(PlayNetwork.Context ctx) {
            this.ctx = ctx;
        }
        public boolean isServerSide(){return ctx.connection().getReceiving()==net.minecraft.network.protocol.PacketFlow.SERVERBOUND;}
        public boolean isClientSide(){return !isServerSide();}
        public ServerPlayer getSender() {
            return ctx.sender();
        }
        public Connection getConnection() {
            return ctx.connection();
        }
        public CompletableFuture<Void> enqueueWork(Runnable r) {
            return ctx.enqueue(r);
        }
        public void setPacketHandled(boolean value) {
            handled = value;
        }
        public boolean getPacketHandled() {
            return handled;
        }
    }
}
