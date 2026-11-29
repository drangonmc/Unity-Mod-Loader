package net.minecraftforge.fml.event.lifecycle;
import java.util.*;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.fml.*;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.characteristic.SelfDestructing;

public final class FMLDedicatedServerSetupEvent extends ParallelDispatchEvent implements SelfDestructing {
    private static final Map<BusGroup,CommandBus<FMLDedicatedServerSetupEvent>> buses=new IdentityHashMap<>();
    public FMLDedicatedServerSetupEvent(ModContainer container,ModLoadingStage stage){super(container,stage);}
    public static synchronized EventBus<FMLDedicatedServerSetupEvent> getBus(BusGroup group){return buses.computeIfAbsent(group,k->new CommandBus<>());}
    public static void fire(List<? extends ModLoadingContext> mods){FMLCommonSetupEvent.dispatch(mods,buses,ModLoadingStage.SIDED_SETUP,FMLDedicatedServerSetupEvent::new);}
    public static synchronized void clear(){buses.values().forEach(CommandBus::clear);buses.clear();}
}
