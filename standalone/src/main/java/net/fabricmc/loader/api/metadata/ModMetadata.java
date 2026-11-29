package net.fabricmc.loader.api.metadata;
import net.fabricmc.loader.api.Version;
public interface ModMetadata {
    java.util.Collection<Person> getAuthors();
    java.util.Collection<Person> getContributors();
    java.util.Collection<String> getProvides();
    ContactInformation getContact();
    ModEnvironment getEnvironment();
    java.util.Collection<String> getLicense();
    String getId();
    String getName();
    String getDescription();
    java.util.Map<String,CustomValue> getCustomValues();
    Version getVersion();
    String getType();
    boolean containsCustomValue(String key);
    CustomValue getCustomValue(String key);
    java.util.Optional<String> getIconPath(int size);
}
