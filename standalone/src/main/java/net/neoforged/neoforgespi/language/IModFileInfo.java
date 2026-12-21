package net.neoforged.neoforgespi.language;
public interface IModFileInfo {
    String versionString();
    default IConfigurable getConfig(){
        var file=this;
        return new IConfigurable(){public <T> java.util.Optional<T> getConfigElement(String... path){
            return net.minecraftforge.fml.ModList.fileConfig(file.getMods().getFirst().getModId(),path);
        }};
    }
    String getLicense();
    java.util.List<IModInfo> getMods();
    net.neoforged.neoforgespi.locating.IModFile getFile();
}
