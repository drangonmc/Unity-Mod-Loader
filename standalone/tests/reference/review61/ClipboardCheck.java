package qa.sixty;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.function.operation.*;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHolder;
import org.bukkit.World;
import org.bukkit.block.data.type.Stairs;

public final class ClipboardCheck {
    private static com.sk89q.worldedit.EditSession history;
    static void run(World world,String phase) throws Exception {
        var registry=org.bukkit.Bukkit.getServer().getClass().getDeclaredField("worlds");
        registry.setAccessible(true);
        var names=(java.util.Map<?,?>)registry.get(org.bukkit.Bukkit.getServer());
        if(names.get(world.getName().toLowerCase(java.util.Locale.ROOT))!=world)throw new AssertionError("world identity");
        var source=BlockVector3.at(8,100,8);
        var target=BlockVector3.at(12,100,8);
        var weWorld=BukkitAdapter.adapt(world);
        if(phase.equals("read")){verify(world,true);System.out.println("U61 EDIT persisted");return;}
        switch(phase){
            case "write" -> {
                var area=new CuboidRegion(weWorld,source,source.add(1,0,0));
                var clip=new BlockArrayClipboard(area);
                clip.setOrigin(source);
                history=WorldEdit.getInstance().newEditSession(weWorld);
                Operations.complete(new ForwardExtentCopy(history,area,clip,source));
                Operations.complete(new ClipboardHolder(clip).createPaste(history).to(target).build());
                history.flushSession();verify(world,true);System.out.println("U61 EDIT pasted");
            }
            case "undo","redo" -> {
                try(var changes=WorldEdit.getInstance().newEditSession(weWorld)){
                    if(phase.equals("undo"))history.undo(changes);else history.redo(changes);
                    changes.flushSession();
                }
                verify(world,phase.equals("redo"));System.out.println("U61 EDIT "+phase);
                if(phase.equals("redo")){history.close();history=null;}
            }
            default -> throw new IllegalArgumentException(phase);
        }
    }
    private static void verify(World world,boolean pasted){
        var stairs=(Stairs)world.getBlockAt(12,100,8).getBlockData();
        String facing=stairs.getFacing().name();
        if(!facing.equals(pasted?"EAST":"WEST"))throw new AssertionError("destination stair "+facing);
    }
}
