package qa.review71;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.world.block.BlockTypes;
import org.bukkit.Bukkit;
import org.bukkit.Material;

final class BukkitEdit {
    static void verify()throws Exception{
        var world=Bukkit.getWorlds().getFirst();
        var handle=BukkitAdapter.adapt(world);
        var region=new CuboidRegion(handle,BlockVector3.at(1,204,1),BlockVector3.at(3,204,3));
        var api=WorldEdit.getInstance();
        try(var session=api.newEditSession(handle)){
            BukkitProbe.check(session.setBlocks(region,BlockTypes.GOLD_BLOCK.getDefaultState())==9,"set count");
            session.flushSession();
            check(Material.GOLD_BLOCK);
            try(var undo=api.newEditSession(handle)){session.undo(undo);undo.flushSession();}
            check(Material.AIR);
            try(var redo=api.newEditSession(handle)){session.redo(redo);redo.flushSession();}
            check(Material.GOLD_BLOCK);
            var copy=new com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard(region);
            copy.setOrigin(region.getMinimumPoint());
            var capture=new com.sk89q.worldedit.function.operation.ForwardExtentCopy(
                session,region,copy,region.getMinimumPoint());
            capture.setCopyingEntities(false);
            com.sk89q.worldedit.function.operation.Operations.complete(capture);
            try(var paste=api.newEditSession(handle)){
                var operation=new com.sk89q.worldedit.session.ClipboardHolder(copy).createPaste(paste)
                        .to(BlockVector3.at(8,204,1)).build();
                com.sk89q.worldedit.function.operation.Operations.complete(operation);
                paste.flushSession();
                check(8,Material.GOLD_BLOCK);
                try(var undo=api.newEditSession(handle)){paste.undo(undo);undo.flushSession();}
                check(8,Material.AIR);
                try(var redo=api.newEditSession(handle)){paste.redo(redo);redo.flushSession();}
                check(8,Material.GOLD_BLOCK);
            }
        }
    }
    private static void check(Material expected){
        check(1,expected);
    }
    private static void check(int first,Material expected){
        for(int x=first;x<first+3;x++)for(int z=1;z<=3;z++)
            BukkitProbe.check(Bukkit.getWorlds().getFirst().getBlockAt(x,204,z).getType()==expected,"WE content "+x+" "+z+" "+expected);
    }
}
