package net.minecraftforge.common;

import java.util.function.*;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.ModLoadingContext;
public class MinecraftForge {
    public static final EventBusMigrationHelper EVENT_BUS=EventBusMigrationHelper.INSTANCE;
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void registerConfigScreen(Function factory) {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenFactory.class,()->new ConfigScreenFactory(factory));
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void registerConfigScreen(BiFunction factory) {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenFactory.class,()->new ConfigScreenFactory(factory));
    }
}
