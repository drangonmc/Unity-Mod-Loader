package net.minecraftforge.forgespi.language;
import java.util.List;
public interface IModFileInfo {
    String getLicense();
    List<IModInfo> getMods();
    net.minecraftforge.forgespi.locating.IModFile getFile();
}
