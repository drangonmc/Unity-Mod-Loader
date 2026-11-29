package net.minecraftforge.fml.loading.moddiscovery;
public final class ModInfo implements net.minecraftforge.forgespi.language.IModInfo {
    private final net.minecraftforge.forgespi.language.IModInfo source;private final ModFileInfo file;
    public ModInfo(net.minecraftforge.forgespi.language.IModInfo source,ModFileInfo file){this.source=source;this.file=file;}
    public String getModId(){return source.getModId();}
    public <T> java.util.Optional<T> getConfigElement(String... path){return net.minecraftforge.fml.ModList.configValue(getModId(),path);}
    public String getNamespace(){return source.getNamespace();}
    public String getDisplayName(){return source.getDisplayName();}
    public String getDescription(){return source.getDescription();}
    public org.apache.maven.artifact.versioning.ArtifactVersion getVersion(){return source.getVersion();}
    public ModFileInfo getOwningFile(){return file;}
}
