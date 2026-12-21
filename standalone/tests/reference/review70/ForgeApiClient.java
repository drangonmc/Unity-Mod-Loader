import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;

/** Exercise physical-client construction with the original client JAR on the classpath, without opening a window. */
public final class ForgeApiClient {
    private static final class Invalid extends FluidType implements IClientFluidTypeExtensions {
        Invalid() { super(Properties.create()); }
        @Override public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) { consumer.accept(this); }
    }
    private static final class Valid extends FluidType {
        Valid() { super(Properties.create()); }
        @Override public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
            consumer.accept(new IClientFluidTypeExtensions() {});
        }
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (ForgeApiClient.class.getClassLoader().getResource("net/minecraft/client/Minecraft.class") == null) throw new AssertionError("Requires client SDK classpath");
        boolean rejected = false;
        try { new Invalid(); } catch (IllegalStateException expected) { rejected = true; }
        if (!rejected) throw new AssertionError("Accepted itself as render properties");
        if (!(new Valid().getRenderPropertiesInternal() instanceof IClientFluidTypeExtensions))
            throw new AssertionError("Lost separate extension");
        Files.writeString(Path.of(args[0]), new Gson().toJson(Map.of("selfRejected",true,"separateAccepted",true)));
    }
}
