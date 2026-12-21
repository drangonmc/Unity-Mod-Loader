package net.neoforged.fml.loading.moddiscovery;
public final class ModFile implements net.neoforged.neoforgespi.locating.IModFile {
    private final ModFileInfo info;
    public ModFile(ModFileInfo info){this.info=info;}
    public java.nio.file.Path getFilePath(){return info.source.getFile().getFilePath();}
    @Override public net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes getDiscoveryAttributes(){
        var result=net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes.DEFAULT;
        var loader=getClass().getClassLoader();
        if(loader instanceof mc.unity.bootstrap.GameLoader game){
            var parent=game.containers().get(getFilePath());
            if(parent!=null)for(var candidate:net.neoforged.fml.loading.LoadingModList.get().getModFiles()){
                if(candidate.getFile().getFilePath().equals(parent))return result.withParent(candidate.getFile());
            }
        }
        return result;
    }
    public String getFileName(){return getFilePath().getFileName().toString();}
    public java.nio.file.Path findResource(String... path){return info.source.getFile().findResource(path);}
    private net.neoforged.fml.jarcontents.JarContents contents;
    public synchronized net.neoforged.fml.jarcontents.JarContents getContents(){
        if(contents==null){
            try{
                var path=getFilePath();
                contents=java.nio.file.Files.exists(path)?net.neoforged.fml.jarcontents.JarContents.ofPath(path):
                    net.neoforged.fml.jarcontents.JarContents.empty(path);
                mc.unity.runtime.Platforms.ownResource(contents);
            }catch(java.io.IOException error){throw new java.io.UncheckedIOException("Opening mod contents "+getFilePath(),error);}
        }
        return contents;
    }
    public ModFileInfo getModFileInfo(){return info;}
}
