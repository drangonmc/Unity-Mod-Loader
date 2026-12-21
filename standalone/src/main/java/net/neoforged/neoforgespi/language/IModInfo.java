package net.neoforged.neoforgespi.language;
public interface IModInfo {
    default IModLanguageLoader getLoader(){return mc.unity.runtime.Platforms.language(getModId());}
    org.apache.maven.artifact.versioning.ArtifactVersion getVersion();
    String getModId();
    String getDisplayName();
    default java.util.Optional<String> getLogoFile(){
        return getConfig().<String>getConfigElement("logoFile").or(()->java.util.Optional.ofNullable(getOwningFile()).flatMap(f->f.getConfig().getConfigElement("logoFile")));
    }
    String getDescription();
    default java.util.Map<String,Object> getModProperties(){
        Object value=getConfig().getConfigElement("properties").orElse(null);
        if(value instanceof com.electronwill.nightconfig.core.UnmodifiableConfig config)return java.util.Map.copyOf(config.valueMap());
        if(value instanceof java.util.Map<?,?> map){var out=new java.util.LinkedHashMap<String,Object>();map.forEach((k,v)->out.put(k.toString(),v));return java.util.Map.copyOf(out);}
        return java.util.Map.of();
    }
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
