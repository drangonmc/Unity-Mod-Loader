package net.minecraftforge.client;
import java.util.function.*;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.fml.*;
public class ConfigScreenHandler {
    public record ConfigScreenFactory(BiFunction<Minecraft,Screen,Screen> screenFunction) implements IExtensionPoint<ConfigScreenFactory>{
        public ConfigScreenFactory(Function<Screen,Screen> fn){this((mc,screen)->fn.apply(screen));}
    }
    public static Optional<BiFunction<Minecraft,Screen,Screen>> getScreenFactoryFor(net.minecraftforge.forgespi.language.IModInfo info){
        return ModList.getModContainerById(info.getModId()).flatMap(c->c.getCustomExtension(ConfigScreenFactory.class)).map(ConfigScreenFactory::screenFunction);
    }
}
