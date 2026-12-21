/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforgespi.language;

import java.util.List;
import java.util.Map;
import net.neoforged.neoforgespi.locating.IModFile;
import org.apache.maven.artifact.versioning.VersionRange;
import org.jetbrains.annotations.Nullable;

public interface IModFileInfo {
    List<IModInfo> getMods();

    record LanguageSpec(@Nullable String languageName, @Nullable VersionRange acceptedVersions) {}

    default List<LanguageSpec> requiredLanguageLoaders() {
        var config=getConfig();
        return List.of(new LanguageSpec(config.<String>getConfigElement("modLoader").orElse(null),
            config.<String>getConfigElement("loaderVersion").map(MavenVersionAdapter::createFromVersionSpec).orElse(null)));
    }

    default boolean showAsResourcePack() { return getConfig().<Boolean>getConfigElement("showAsResourcePack").orElse(false); }

    default boolean showAsDataPack() { return getConfig().<Boolean>getConfigElement("showAsDataPack").orElse(false); }

    default Map<String, Object> getFileProperties() {return ConfigNode.fields(getConfig().getConfigElement("properties").orElse(null));}

    String getLicense();

    String versionString();

    default List<String> usesServices() {return List.copyOf(getConfig().<List<String>>getConfigElement("services").orElse(List.of()));}

    IModFile getFile();

    default IConfigurable getConfig() {
        var file=this;
        return new IConfigurable(){
            public <T> java.util.Optional<T> getConfigElement(String... path){
                return net.minecraftforge.fml.ModList.fileConfig(file.getMods().getFirst().getModId(),path);
            }
        };
    }
}
