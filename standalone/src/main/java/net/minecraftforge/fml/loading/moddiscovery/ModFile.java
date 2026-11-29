package net.minecraftforge.fml.loading.moddiscovery;
public final class ModFile implements net.minecraftforge.forgespi.locating.IModFile {
    private final ModFileInfo info;
    public ModFile(ModFileInfo info){this.info=info;}
    public java.nio.file.Path getFilePath(){return info.source.getFile().getFilePath();}
    public String getFileName(){return getFilePath().getFileName().toString();}
    public java.nio.file.Path findResource(String... path){return info.source.getFile().findResource(path);}
    public ModFileInfo getModFileInfo(){return info;}
}
