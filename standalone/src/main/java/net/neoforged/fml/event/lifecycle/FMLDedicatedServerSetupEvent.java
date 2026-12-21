package net.neoforged.fml.event.lifecycle;
import java.util.concurrent.Executor;
import net.neoforged.fml.ModContainer;
public final class FMLDedicatedServerSetupEvent extends ParallelDispatchEvent {
    public FMLDedicatedServerSetupEvent(net.neoforged.fml.ModContainer container,net.neoforged.fml.DeferredWorkQueue queue){super(container,queue);}
    public FMLDedicatedServerSetupEvent(ModContainer container, Executor queue) { super(container, queue); }
}
