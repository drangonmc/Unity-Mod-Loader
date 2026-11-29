package net.minecraftforge.forgespi.language;
import java.util.List;
public interface IModFileInfo {
    String getLicense();
    default String versionString(){return getMods().getFirst().getVersion().toString();}
    List<IModInfo> getMods();
    net.minecraftforge.forgespi.locating.IModFile getFile();
}
