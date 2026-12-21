package qa.purity;

import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.*;

public final class ResourcesPlugin extends org.bukkit.plugin.java.JavaPlugin {
    private Timer timer;
    private ScheduledExecutorService factory;
    private ScheduledExecutorService direct;
    public boolean onCommand(org.bukkit.command.CommandSender sender,org.bukkit.command.Command command,String label,String[] args) {
        if(command.getName().equals("resourceentities")){
            var world=getServer().getWorlds().getFirst();
            var inside=new java.util.UUID(0,(54L<<32)|1);var outside=new java.util.UUID(0,(54L<<32)|2);
            var chunk=world.getChunkAt(-21,22);
            boolean loadedBefore=chunk.isEntitiesLoaded();
            var first=chunk.getEntities();
            var ids=java.util.Arrays.stream(first).map(org.bukkit.entity.Entity::getUniqueId).toList();
            if(java.util.Collections.frequency(ids,inside)!=1 || ids.contains(outside))throw new AssertionError("chunk membership "+ids);
            var other=java.util.Arrays.stream(world.getChunkAt(-20,22).getEntities()).map(org.bukkit.entity.Entity::getUniqueId).toList();
            if(java.util.Collections.frequency(other,outside)!=1 || other.contains(inside) || !chunk.isEntitiesLoaded())throw new AssertionError("adjacent membership "+other);
            var registries=io.papermc.paper.registry.RegistryAccess.registryAccess();
            var particles=registries.getRegistry(io.papermc.paper.registry.RegistryKey.PARTICLE_TYPE);
            if(particles.getOrThrow(org.bukkit.NamespacedKey.minecraft("flame"))!=org.bukkit.Particle.FLAME ||
                    particles.stream().filter(v->v==org.bukkit.Particle.FLAME).count()!=1 ||
                    particles.get(org.bukkit.NamespacedKey.minecraft("no_such_particle"))!=null)throw new AssertionError("particle registry");
            var biomes=registries.getRegistry(io.papermc.paper.registry.RegistryKey.BIOME);
            var enchants=registries.getRegistry(io.papermc.paper.registry.RegistryKey.ENCHANTMENT);
            var plains=org.bukkit.NamespacedKey.minecraft("plains");var sharp=org.bukkit.NamespacedKey.minecraft("sharpness");
            if(!biomes.getKeyOrThrow(biomes.getOrThrow(plains)).equals(plains) || !enchants.getKeyOrThrow(enchants.getOrThrow(sharp)).equals(sharp))throw new AssertionError("registry roundtrip");
            sender.sendMessage("U54 CHUNKS left=1 right=1 cross=0 flame/plains/sharpness=ok loadedBefore="+loadedBefore);
            return true;
        }
        if(!command.getName().equals("resourcepaper"))return false;
        if (args.length==1 && args[0].equals("cleanup")) {
            timer.cancel();factory.shutdownNow();direct.shutdownNow();return true;
        }
        var world=getServer().getWorlds().getFirst();var chunk=world.getChunkAt(-1,0);
        var first=chunk.getBlock(15,world.getMinHeight(),0);var last=chunk.getBlock(0,world.getMaxHeight()-1,15);
        if(first.getX()!=-1||first.getZ()!=0||first.getY()!=world.getMinHeight()||last.getX()!=-16||last.getZ()!=15)throw new AssertionError("chunk-local mapping");
        int rejected=0;
        for(int[] xyz:new int[][]{{-1,0,0},{0,0,16},{0,world.getMinHeight()-1,0},{0,world.getMaxHeight(),0}})try{chunk.getBlock(xyz[0],xyz[1],xyz[2]);}catch(IllegalArgumentException expected){rejected++;}
        if(rejected!=4)throw new AssertionError("coordinates accepted");
        var registry=io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(io.papermc.paper.registry.RegistryKey.ATTRIBUTE);
        var attr=registry.getOrThrow(org.bukkit.NamespacedKey.minecraft("max_health"));
        if(attr!=org.bukkit.attribute.Attribute.MAX_HEALTH || attr.getDefaultValue()!=20d || !registry.getKeyOrThrow(attr).equals(attr.getKey()))throw new AssertionError("attribute registry");
        sender.sendMessage("RESOURCE PAPER pos=-1/-16 rejected="+rejected+" "+attr.getKey()+" "+attr.getDefaultValue()+" "+attr.getSentiment()+" "+attr.translationKey());
        return true;
    }
    @Override public void onEnable() {
        timer=new Timer("unsigned-test-timer");
        timer.schedule(new TimerTask(){public void run(){}},TimeUnit.DAYS.toMillis(1));
        factory=Executors.newSingleThreadScheduledExecutor();
        direct=new ScheduledThreadPoolExecutor(1);
        for(var pool:new ScheduledExecutorService[]{factory,direct}) pool.schedule(()->{},1,TimeUnit.DAYS);
        getLogger().info("PURITY scheduled three independently owned resources");
    }
}
