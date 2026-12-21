package mc.unity.plugins;

import org.bukkit.Server;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;

/** Root of the generated Bukkit Server delegate used by classic server implementation lookups. */
public abstract class ServerFacade implements Server {
    @Override public String toString(){return "CraftServer{"+view.getName()+"}";}
    protected final Server view;
    protected final java.util.Map<String,org.bukkit.World> worldsByName=java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());
    void worldChanged(org.bukkit.World world,boolean loaded){
        String name=world.getName().toLowerCase(java.util.Locale.ROOT);
        if(loaded)worldsByName.put(name,world);else worldsByName.remove(name,world);
    }
    public org.bukkit.World getWorld(String name){return worldsByName.get(name.toLowerCase(java.util.Locale.ROOT));}
    public java.util.List<org.bukkit.World> getWorlds(){synchronized(worldsByName){return java.util.List.copyOf(worldsByName.values());}}
    public org.bukkit.World getWorld(java.util.UUID id){return getWorlds().stream().filter(w->w.getUID().equals(id)).findFirst().orElse(null);}
    public org.bukkit.World getWorld(org.bukkit.NamespacedKey key){return getWorlds().stream().filter(w->w.getKey().equals(key)).findFirst().orElse(null);}
    private final MinecraftServer handle;
    protected ServerFacade(Server view, MinecraftServer handle) {this.view=view;this.handle=handle;}
    public DedicatedServer getServer(){return (DedicatedServer)handle;}
    static Server create(Server delegate,MinecraftServer handle) {
        try {return (Server)Class.forName("org.bukkit.craftbukkit.CraftServer",true,ServerFacade.class.getClassLoader())
            .getConstructor(Server.class,MinecraftServer.class).newInstance(delegate,handle);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Server delegate unavailable",e);}
    }
}
