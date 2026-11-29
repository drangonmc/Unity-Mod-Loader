package net.minecraftforge.fml.loading.moddiscovery;
public final class ModFileInfo implements net.minecraftforge.forgespi.language.IModFileInfo {
    final net.minecraftforge.forgespi.language.IModFileInfo source;
    private final ModFile file;
    public ModFileInfo(net.minecraftforge.forgespi.language.IModFileInfo source){this.source=source;this.file=new ModFile(this);}
    public String getLicense(){return source.getLicense();}
    public String versionString(){return source.getMods().getFirst().getVersion().toString();}
    public ModFile getFile(){return file;}
    public java.util.List<net.minecraftforge.forgespi.language.IModInfo> getMods(){return source.getMods().stream().<net.minecraftforge.forgespi.language.IModInfo>map(m->new ModInfo(m,this)).toList();}
}
