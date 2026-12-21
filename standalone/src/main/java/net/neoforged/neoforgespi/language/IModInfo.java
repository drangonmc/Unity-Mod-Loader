/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforgespi.language;

import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforgespi.locating.ForgeFeature;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;

public interface IModInfo {
    // " " will just be the preferred version for Maven, but it will accept anything.
    // The space is very important, else we get a range that doesn't accept anything.
    VersionRange UNBOUNDED = MavenVersionAdapter.createFromVersionSpec(" ");

    default IModLanguageLoader getLoader(){return mc.unity.runtime.Platforms.language(getModId());}
    org.apache.maven.artifact.versioning.ArtifactVersion getVersion();
    String getModId();
    String getDisplayName();
    default java.util.Optional<String> getLogoFile(){
        return getConfig().<String>getConfigElement("logoFile").or(()->java.util.Optional.ofNullable(getOwningFile()).flatMap(f->f.getConfig().getConfigElement("logoFile")));
    }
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

    default List<? extends ModVersion> getDependencies() {
        return net.minecraftforge.fml.ModList.<List<com.electronwill.nightconfig.core.UnmodifiableConfig>>fileConfig(
            getModId(),"dependencies",getModId()).orElse(List.of()).stream()
            .map(row->new ModDependency(this,row)).toList();
    }

    default List<? extends ForgeFeature.Bound> getForgeFeatures() {
        return ConfigNode.fields(net.minecraftforge.fml.ModList.fileConfig(getModId(),"features",getModId()).orElse(null))
            .entrySet().stream().map(e->new ForgeFeature.Bound(e.getKey(),String.valueOf(e.getValue()),this)).toList();
    }

    default Map<String,Object> getModProperties() {
        var table=net.minecraftforge.fml.ModList.fileConfig(getModId(),"modproperties",getModId());
        return ConfigNode.fields(table.or(()->getConfig().getConfigElement("properties")).orElse(null));
    }

    default Optional<URL> getUpdateURL() {
        return getConfig().<String>getConfigElement("updateJSONURL")
            .map(net.neoforged.fml.loading.moddiscovery.ModFileInfo::url);
    }

    default boolean getLogoBlur() {
        return getConfig().<Boolean>getConfigElement("logoBlur")
            .or(()->net.minecraftforge.fml.ModList.fileConfig(getModId(),"logoBlur")).orElse(true);
    }

    enum Ordering {
        BEFORE, AFTER, NONE
    }

    enum DependencySide {
        CLIENT(Dist.CLIENT), SERVER(Dist.DEDICATED_SERVER), BOTH(Dist.values());

        private final Dist[] dist;

        DependencySide(Dist... dist) {
            this.dist = dist;
        }

        public boolean isContained(Dist side) {
            return this == BOTH || dist[0] == side;
        }

        public boolean isCorrectSide() {
            return this == BOTH || FMLLoader.getCurrent().getDist().equals(this.dist[0]);
        }
    }

    enum DependencyType {
        REQUIRED, OPTIONAL,
        /**
         * Prevents the game from loading if the dependency is loaded.
         */
        INCOMPATIBLE,
        /**
         * Shows a warning if the dependency is loaded.
         */
        DISCOURAGED
    }

    interface ModVersion {
        String getModId();

        VersionRange getVersionRange();

        DependencyType getType();

        /**
         * {@return the reason of this dependency}
         * Only displayed if the type is either {@link DependencyType#DISCOURAGED} or {@link DependencyType#INCOMPATIBLE}
         */
        Optional<String> getReason();

        Ordering getOrdering();

        DependencySide getSide();

        void setOwner(IModInfo owner);

        IModInfo getOwner();

        Optional<URL> getReferralURL();
    }
}
