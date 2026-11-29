package net.minecraftforge.forgespi.language;
import org.apache.maven.artifact.versioning.ArtifactVersion;
public interface IModInfo {
    String getModId();String getNamespace();String getDisplayName();String getDescription();ArtifactVersion getVersion();
    IModFileInfo getOwningFile();
}
