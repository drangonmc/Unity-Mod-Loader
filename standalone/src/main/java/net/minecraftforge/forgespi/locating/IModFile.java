package net.minecraftforge.forgespi.locating;
import java.nio.file.Path;
public interface IModFile {
    Path getFilePath();
    Path findResource(String... segments);
    default String getFileName(){return getFilePath().getFileName().toString();}
    net.minecraftforge.forgespi.language.IModFileInfo getModFileInfo();
}
