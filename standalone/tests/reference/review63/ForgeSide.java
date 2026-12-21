package qa.review63;
import com.mojang.serialization.Codec;
import net.minecraft.resources.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.registries.DataPackRegistryEvent;
@Mod("forgeregprobe")
public final class ForgeSide {
    private boolean constructed;
    public ForgeSide(FMLJavaModLoadingContext context){
        FMLConstructModEvent.getBus(context.getModBusGroup()).addListener(event->constructed=true);
        DataPackRegistryEvent.NewRegistry.BUS.addListener(event->{
            if(!constructed)throw new AssertionError("Data registry before construct");
            event.dataPackRegistry(ResourceKey.createRegistryKey(Identifier.parse("review63:forge")),Codec.STRING,Codec.STRING);
        });
    }
}
