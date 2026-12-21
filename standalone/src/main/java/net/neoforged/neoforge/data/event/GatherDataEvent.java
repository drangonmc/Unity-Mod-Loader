package net.neoforged.neoforge.data.event;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.IModBusEvent;
/** Data generation listeners may register during normal game startup. */
public abstract class GatherDataEvent extends Event implements IModBusEvent {
    private final DataGenerator generator;
    private final ModContainer owner;
    private CompletableFuture<HolderLookup.Provider> registriesWithModdedEntries;
    protected GatherDataEvent(ModContainer owner, DataGenerator generator,
                              CompletableFuture<HolderLookup.Provider> lookup) {
        this.owner = Objects.requireNonNull(owner);
        this.generator = Objects.requireNonNull(generator);
        registriesWithModdedEntries = Objects.requireNonNull(lookup);
    }
    @FunctionalInterface public interface DataProviderFromOutput<T extends net.minecraft.data.DataProvider> {
        T create(net.minecraft.data.PackOutput output);
    }
    public <T extends net.minecraft.data.DataProvider> T createProvider(DataProviderFromOutput<T> factory){
        return generator.getVanillaPack(true).addProvider(factory::create);
    }
    private java.util.Map<net.minecraft.server.packs.PackType,net.minecraft.server.packs.resources.ResourceManager> resources=java.util.Map.of();
    public net.minecraft.server.packs.resources.ResourceManager getResourceManager(net.minecraft.server.packs.PackType type){
        return resources.getOrDefault(type,net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE);
    }
    public void unityResources(java.util.Map<net.minecraft.server.packs.PackType,net.minecraft.server.packs.resources.ResourceManager> managers){resources=java.util.Map.copyOf(managers);}
    public ModContainer getModContainer() { return owner; }
    public DataGenerator getGenerator() { return generator; }
    public CompletableFuture<HolderLookup.Provider> getLookupProvider() { return registriesWithModdedEntries; }
    public static final class Client extends GatherDataEvent {
        public Client(ModContainer owner, DataGenerator generator,
                      CompletableFuture<HolderLookup.Provider> lookup) {
            super(owner, generator, lookup);
        }
    }
    public static final class Server extends GatherDataEvent {
        public Server(ModContainer owner, DataGenerator generator,
                      CompletableFuture<HolderLookup.Provider> lookup) {
            super(owner, generator, lookup);
        }
    }
}
