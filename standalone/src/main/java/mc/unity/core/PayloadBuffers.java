package mc.unity.core;

import java.util.function.Consumer;
import java.util.function.Function;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;

/** Cap the mod's writable packet body before invoking its codec. Commit the header and body together. */
public final class PayloadBuffers {
    private PayloadBuffers(){}
    public interface Decorated {
        Function<ByteBuf,RegistryFriendlyByteBuf> unityDecorator();
        void unityDecorator(Function<ByteBuf,RegistryFriendlyByteBuf> factory);
    }
    private record Layer(net.minecraft.core.RegistryAccess registries,Function<ByteBuf,RegistryFriendlyByteBuf> factory,Layer parent){}
    private static final ThreadLocal<Layer> PROTOCOL=new ThreadLocal<>();
    /** Resolve the typed factory first. The one-argument call then wraps the same factory
     * so both platform ABIs can decorate the buffer without losing connection state. */
    public static void begin(net.minecraft.core.RegistryAccess registries,Function<ByteBuf,RegistryFriendlyByteBuf> factory){
        PROTOCOL.set(new Layer(registries,java.util.Objects.requireNonNull(factory),PROTOCOL.get()));
    }
    public static Function<ByteBuf,RegistryFriendlyByteBuf> current(net.minecraft.core.RegistryAccess registries){
        var layer=PROTOCOL.get();
        return layer!=null && layer.registries==registries?layer.factory:null;
    }
    public static void end(){
        var layer=PROTOCOL.get();
        if(layer==null)throw new IllegalStateException("No protocol decorator");
        if(layer.parent==null)PROTOCOL.remove();else PROTOCOL.set(layer.parent);
    }
    /** Keep the protocol's actual decorator, including connection state or a provider's buffer subclass. */
    public static Function<ByteBuf,RegistryFriendlyByteBuf> remember(Function<ByteBuf,RegistryFriendlyByteBuf> factory) {
        java.util.Objects.requireNonNull(factory);
        return raw->{
            var view=factory.apply(raw);
            ((Decorated)view).unityDecorator(factory);
            return view;
        };
    }
    private static FriendlyByteBuf view(FriendlyByteBuf destination,ByteBuf body){
        if(destination instanceof Decorated d && d.unityDecorator()!=null){
            var wrapped=d.unityDecorator().apply(body);
            if(wrapped==destination || wrapped.unwrap()!=body)
                throw new IllegalArgumentException("Play decorator must wrap the supplied payload buffer");
            return wrapped;
        }
        return destination instanceof RegistryFriendlyByteBuf game
            ?new RegistryFriendlyByteBuf(body,game.registryAccess()):new FriendlyByteBuf(body);
    }
    static void write(FriendlyByteBuf destination, Identifier id, int limit,
                      Consumer<FriendlyByteBuf> encode) {
        ByteBuf body = destination.alloc().buffer(Math.min(128, limit), limit);
        try {
            FriendlyByteBuf view = view(destination,body);
            try {
                encode.accept(view);
            } catch (IndexOutOfBoundsException invalid) {
                throw new IllegalArgumentException("Invalid payload write " + id + " (limit " + limit + ")",
                                                   invalid);
            }
            int mark = destination.writerIndex();
            try {
                destination.writeIdentifier(id);
                destination.writeBytes(body, 0, body.writerIndex());
            } catch (RuntimeException | Error failure) {
                destination.writerIndex(mark);
                throw failure;
            }
        } finally {
            body.release();
        }
    }
}
