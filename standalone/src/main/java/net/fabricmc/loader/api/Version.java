package net.fabricmc.loader.api;
public interface Version extends Comparable<Version> {
    String getFriendlyString();
    static Version parse(String value)throws VersionParsingException {
        return net.fabricmc.loader.impl.util.version.VersionParser.parse(value,false);
    }
}
