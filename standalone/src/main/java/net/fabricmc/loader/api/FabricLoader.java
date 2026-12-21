package net.fabricmc.loader.api;
import net.fabricmc.api.EnvType;
import java.nio.file.*;
import java.util.*;
public interface FabricLoader {
    static FabricLoader getInstance() {
        return mc.unity.adapter.fabric.LoaderView.INSTANCE;
    }
    EnvType getEnvironmentType();
    @Deprecated Object getGameInstance();
    String[] getLaunchArguments(boolean sanitize);
    default String getRawGameVersion(){return "26.2";}
    Path getGameDir();
    Path getConfigDir();
    boolean isDevelopmentEnvironment();
    boolean isModLoaded(String id);
    Optional<ModContainer> getModContainer(String id);
    Collection<ModContainer> getAllMods();
    ObjectShare getObjectShare();
    default java.io.File getConfigDirectory(){return getConfigDir().toFile();}
    default java.io.File getGameDirectory(){return getGameDir().toFile();}
    default <T> void invokeEntrypoints(String key,Class<T> type,java.util.function.Consumer<? super T> invoker){
        EntrypointException failure=null;
        for(var container:getEntrypointContainers(key,type)){
            try{invoker.accept(container.getEntrypoint());}
            catch(Throwable ex){
                if(ex instanceof VirtualMachineError vm)throw vm;
                if(ex instanceof ThreadDeath death)throw death;
                var wrapped=new EntrypointException(key,container.getProvider().getMetadata().getId(),ex);
                if(failure==null)failure=wrapped;else failure.addSuppressed(wrapped);
            }
        }
        if(failure!=null)throw failure;
    }
    MappingResolver getMappingResolver();
    <T> List<net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>>
    getEntrypointContainers(String key, Class<T> type);
    default<T> List<T> getEntrypoints(String key, Class<T> type) {
        return getEntrypointContainers(key, type)
            .stream()
            .map(net.fabricmc.loader.api.entrypoint.EntrypointContainer::getEntrypoint)
            .toList();
    }
}
