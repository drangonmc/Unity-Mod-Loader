package net.neoforged.neoforgespi.language;
public interface IConfigurable {
    <T> java.util.Optional<T> getConfigElement(String... path);
    default java.util.List<? extends IConfigurable> getConfigList(String... path) {
        return this.<java.util.List<?>>getConfigElement(path).orElse(java.util.List.of()).stream()
            .map(ConfigNode::new).toList();
    }
}
