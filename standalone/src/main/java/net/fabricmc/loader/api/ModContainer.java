package net.fabricmc.loader.api;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.metadata.ModMetadata;
public interface ModContainer {
    net.fabricmc.loader.api.metadata.ModOrigin getOrigin();
    ModMetadata getMetadata();
    List<Path> getRootPaths();
    @Deprecated default Path getRoot(){return getRootPath();}
    @Deprecated default Path getRootPath(){return getRootPaths().getFirst();}
    default Path getPath(String name){
        var root=getRootPaths().getFirst();var path=root.resolve(name).normalize();
        if(!path.startsWith(root))throw new IllegalArgumentException("Path outside mod root");
        return findPath(name).orElse(path);
    }
    default Optional<Path> findPath(String name) {
        for (var root : getRootPaths()) {
            var p = root.resolve(name).normalize();
            if (p.startsWith(root) && Files.exists(p))
                return Optional.of(p);
        }
        return Optional.empty();
    }
    Optional<ModContainer> getContainingMod();
    Collection<ModContainer> getContainedMods();
}
