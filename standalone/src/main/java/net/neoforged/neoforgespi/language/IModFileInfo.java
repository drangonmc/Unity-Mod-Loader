package net.neoforged.neoforgespi.language;
public interface IModFileInfo {
    String getLicense();
    java.util.List<IModInfo> getMods();
    net.neoforged.neoforgespi.locating.IModFile getFile();
}
