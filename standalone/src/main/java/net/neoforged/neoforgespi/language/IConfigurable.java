package net.neoforged.neoforgespi.language;
public interface IConfigurable {
    <T> java.util.Optional<T> getConfigElement(String... path);
}
