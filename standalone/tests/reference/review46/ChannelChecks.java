package mc.unity.core;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import mc.unity.adapter.neoforge.RecipeSync;
public class ChannelChecks {
    record Probe(Type<Probe> type) implements CustomPacketPayload {}
    static void run(int count){
        RecipeSync.clear();PlayNetwork.clear();RecipeSync.install();
        for(int i=0;i<count;i++){
            var id=Identifier.parse("qa46:ch"+i);var type=new CustomPacketPayload.Type<Probe>(id);
            StreamCodec<RegistryFriendlyByteBuf,Probe> codec=StreamCodec.unit(new Probe(type));
            PlayNetwork.register(id,"1",PacketFlow.CLIENTBOUND,type,codec,(packet,context)->{},true,true);
        }
        if(!PlayNetwork.manifest().isEmpty())throw new AssertionError("optional channel in required manifest");
    }
    public static void main(String[] args) {
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
        run(0);if(PlayNetwork.offers(PacketFlow.CLIENTBOUND).size()!=1)throw new AssertionError("missing recipe offer");
        run(256);if(PlayNetwork.offers(PacketFlow.CLIENTBOUND).size()!=256)throw new AssertionError("legacy channel budget");
        try {run(257);throw new AssertionError("accepted 257 mod channels");}
        catch(IllegalStateException expected){if(!expected.getMessage().contains("limit"))throw expected;}
        System.out.println("PASS optional recipe offer, empty required manifest and 256 mod channels");
    }
}

