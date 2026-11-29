package net.neoforged.neoforge.network.registration;
import net.minecraft.network.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
public final class NetworkRegistry {
    public static boolean hasChannel(ICommonPacketListener listener,Identifier id){return listener.hasChannel(id);}
    public static boolean hasChannel(Connection connection,ConnectionProtocol protocol,Identifier id){
        var listener=connection.getPacketListener();
        return listener!=null && listener.protocol()==protocol && listener instanceof ICommonPacketListener peer && peer.hasChannel(id);
    }
}
