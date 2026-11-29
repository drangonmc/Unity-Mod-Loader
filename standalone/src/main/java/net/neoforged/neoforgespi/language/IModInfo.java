package net.neoforged.neoforgespi.language;
public interface IModInfo {
    org.apache.maven.artifact.versioning.ArtifactVersion getVersion();
    String getModId();
    String getDisplayName();
    String getDescription();
    default IModFileInfo getOwningFile() {
        return net.neoforged.fml.loading.LoadingModList.get().getModFileById(getModId());
    }
    default IConfigurable getConfig() {
        return new IConfigurable() {
            public <T> java.util.Optional<T> getConfigElement(String... path) {
                return net.minecraftforge.fml.ModList.configValue(getModId(), path);
            }
        };
    }
    default java.util.Optional<java.net.URL> getModURL() {
        return getConfig().<String>getConfigElement("modUrl").map(net.neoforged.fml.loading.moddiscovery.ModFileInfo::url);
    }
    default String getNamespace() { return getModId(); }
}
