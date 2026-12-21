package net.neoforged.neoforgespi.locating;
public interface IModFile {
    default ModFileDiscoveryAttributes getDiscoveryAttributes(){return ModFileDiscoveryAttributes.DEFAULT;}
    default java.util.List<net.neoforged.neoforgespi.language.IModInfo> getModInfos(){return getModFileInfo().getMods();}
    default String getId(){return getModFileInfo().getMods().getFirst().getModId();}
    default net.neoforged.neoforgespi.language.ModFileScanData getScanResult(){return net.neoforged.fml.ModList.scan(getModFileInfo());}
    net.neoforged.fml.jarcontents.JarContents getContents();
    java.nio.file.Path getFilePath(); String getFileName(); java.nio.file.Path findResource(String... path);
    net.neoforged.neoforgespi.language.IModFileInfo getModFileInfo();
}
