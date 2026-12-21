package net.neoforged.fml.loading.moddiscovery.locators;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.*;

public final class ModsFolderLocator implements IModFileCandidateLocator {
    private final Path directory;
    private final String id;
    public ModsFolderLocator(){this(net.neoforged.fml.loading.FMLPaths.MODSDIR.get(),"mods folder");}
    public ModsFolderLocator(Path path,String identifier){
        directory=path.toAbsolutePath().normalize();
        id=Objects.requireNonNull(identifier);
    }
    public String toString(){return id;}
    public void findCandidates(ILaunchContext context,IDiscoveryPipeline pipeline){
        if(!Files.isDirectory(directory))return;
        try(var files=Files.list(directory)){
            for(Path file:files.sorted().toList()){
                String name=file.getFileName().toString();
                if(!name.toLowerCase(Locale.ROOT).endsWith(".jar") || name.startsWith(".") ||
                    !Files.isRegularFile(file) || Files.isHidden(file) || context.isLocated(file))continue;
                pipeline.addPath(file,ModFileDiscoveryAttributes.DEFAULT.withLocator(this),
                    IncompatibleFileReporting.WARN_ON_KNOWN_INCOMPATIBILITY);
            }
        }catch(IOException failure){throw new UncheckedIOException(directory.toString(),failure);}
    }
}
