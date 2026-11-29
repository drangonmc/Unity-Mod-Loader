package net.neoforged.neoforgespi.earlywindow;
/** Services run after the selected NeoForge domain is known and before Minecraft creates a graphics context. */
public interface GraphicsBootstrapper { String name(); void bootstrap(String[] arguments); }
