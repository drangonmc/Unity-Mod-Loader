package net.neoforged.fml.loading.moddiscovery;
public final class ModFileInfo implements net.neoforged.neoforgespi.language.IModFileInfo {
    final net.minecraftforge.forgespi.language.IModFileInfo source;
    private final ModFile file;
    public ModFileInfo(net.minecraftforge.forgespi.language.IModFileInfo source){this.source=source;this.file=new ModFile(this);}
    public static java.net.URL url(String value) {
        if(value==null || value.isBlank())return null;
        try { return java.net.URI.create(value.strip()).toURL(); }
        catch (java.net.MalformedURLException e) { throw new IllegalArgumentException("Invalid mod metadata URL", e); }
    }
    public java.net.URL getIssueURL() {
        return net.minecraftforge.fml.ModList.issueTracker(source.getMods().getFirst().getModId()).map(ModFileInfo::url).orElse(null);
    }
    public <T> java.util.Optional<T> getConfigElement(String... path){return net.minecraftforge.fml.ModList.fileConfig(source.getMods().getFirst().getModId(),path);}
    public String getLicense(){return source.getLicense();}
    public String versionString(){return source.getMods().getFirst().getVersion().toString();}
    public ModFile getFile(){return file;}
    public java.util.List<net.neoforged.neoforgespi.language.IModInfo> getMods(){return source.getMods().stream().<net.neoforged.neoforgespi.language.IModInfo>map(m->new ModInfo(m,this)).toList();}
}
