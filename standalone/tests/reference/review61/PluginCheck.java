package qa.sixty;

import java.util.UUID;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.util.profile.Profile;
import com.sk89q.worldedit.bukkit.WorldEditPlugin;
import com.sk89q.worldedit.world.block.BlockTypes;

public final class PluginCheck extends JavaPlugin {
    private static final UUID PROFILE=UUID.fromString("73457f40-b49a-4522-8b73-000000000060");
    @Override public boolean onCommand(CommandSender sender, Command cmd,String label,String[] args){
        var cache=WorldGuard.getInstance().getProfileCache();
        if(args[0].equals("write")){
            if(cache.getIfPresent(PROFILE)!=null)throw new AssertionError("stale fixture");
            cache.put(new Profile(PROFILE,"UnityCacheProbe"));
        }
        var restored=cache.getIfPresent(PROFILE);
        if(restored==null||!"UnityCacheProbe".equals(restored.getName()))throw new AssertionError("profile missing");
        getLogger().info("U60 PROFILE "+args[0]+" "+restored.getName());
        var edit=getServer().getPluginManager().getPlugin("WorldEdit");
        Object selected;
        try{
            var lookup=WorldEditPlugin.class.getDeclaredMethod("getBukkitImplAdapter");
            lookup.setAccessible(true);
            selected=lookup.invoke(edit);
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        if(selected!=null){
            if(BlockTypes.OAK_STAIRS.getPropertyMap().isEmpty())throw new AssertionError("no stair properties");
            getLogger().info("U60 EDIT active "+selected.getClass().getName()+" stairs="+BlockTypes.OAK_STAIRS.getPropertyMap().keySet());
        }else{
            String reason="not selected";
            try{
                var adapter=Class.forName("com.sk89q.worldedit.bukkit.adapter.impl.v26_2.PaperweightAdapter",true,edit.getClass().getClassLoader());
                adapter.getConstructor().newInstance();
            }catch(ReflectiveOperationException|LinkageError failure){
                var chain=new java.util.ArrayList<String>();
                for(Throwable error=failure;error!=null;error=error.getCause())chain.add(error.toString());
                reason=String.join(" -> ",chain);
            }
            getLogger().info("U60 EDIT unavailable "+reason);
        }
        try{ClipboardCheck.run(getServer().getWorlds().stream().filter(w->w.getEnvironment()==org.bukkit.World.Environment.NORMAL).findFirst().orElseThrow(),args[0]);}
        catch(Throwable fail){fail.printStackTrace();getLogger().severe("U61 EDIT FAILED "+fail);return true;}
        getLogger().info("U60 PLUGIN DONE");
        return true;
    }
}
