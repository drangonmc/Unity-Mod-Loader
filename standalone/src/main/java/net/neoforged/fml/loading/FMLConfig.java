package net.neoforged.fml.loading;
public final class FMLConfig {
    public enum ConfigValue { EARLY_WINDOW_CONTROL }
    public static boolean getBoolConfigValue(ConfigValue value){
        java.util.Objects.requireNonNull(value);
        // The independent host gives the vanilla client sole ownership of the initial window.
        return false;
    }
}
