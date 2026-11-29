package net.minecraftforge.network;
import mc.unity.adapter.forge.PlayChannels;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraftforge.network.payload.PayloadConnection;
public final class ChannelBuilder {
    private final Identifier name;
    private int version;
    private Channel.VersionTest accepted;
    private boolean missingServer,missingClient;
    public ChannelBuilder optional(){return optionalServer().optionalClient();}
    public ChannelBuilder optionalServer(){missingServer=true;return this;}
    public ChannelBuilder optionalClient(){missingClient=true;return this;}
    private boolean negotiatesPresence(){
        if(missingServer!=missingClient)mc.unity.core.PlayNetwork.requirePeer(name,!missingServer,!missingClient);
        return missingServer || missingClient;
    }
    private ChannelBuilder(Identifier name) {
        this.name = name;
    }
    public static ChannelBuilder named(Identifier name) {
        return new ChannelBuilder(name);
    }
    public static ChannelBuilder named(String name) {
        return named(Identifier.parse(name));
    }
    public ChannelBuilder networkProtocolVersion(int version) {
        this.version = version;
        return this;
    }
    public ChannelBuilder acceptedVersions(Channel.VersionTest policy) {
        accepted = policy;
        return this;
    }
    public EventNetworkChannel eventNetworkChannel(){return new EventNetworkChannel(name,version,accepted==null?Channel.VersionTest.exact(version):accepted,negotiatesPresence());}
    public SimpleChannel simpleChannel(){var base=accepted==null?Channel.VersionTest.exact(version):accepted;return new SimpleChannel(name,version,negotiatesPresence()?(status,v)->status!=Channel.VersionTest.Status.PRESENT || base.accepts(status,v):base);}
    public PayloadConnection<CustomPacketPayload> payloadChannel() {checkPolicy();return PlayChannels.create(name, version, negotiatesPresence());}
    private void checkPolicy(){
        if (accepted != null
            && (!(accepted instanceof Channel.VersionTest.Exact exact) || exact.version() != version))
            throw new IllegalArgumentException(
                "This Beta supports exact Forge play channel versions: " + name);
    }
}
