import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.nbt.*;

/** Read the stopped network and player files without Unity or the mods on the reader's class path. */
final class SavedBulk {
    static CompoundTag tile(Path world,int x,int y,int z)throws Exception{
        var dir=world.resolve("dimensions/minecraft/overworld/region");
        if(!Files.isDirectory(dir))dir=world.resolve("region");
        for(var entry:SavedWorld.region(dir,x,z).getListOrEmpty("block_entities")){
            var n=(CompoundTag)entry;
            if(n.getIntOr("x",0)==x && n.getIntOr("y",0)==y && n.getIntOr("z",0)==z)return n;
        }
        throw new AssertionError("Missing block entity "+x+","+y+","+z);
    }
    static int count(Tag n,String id,int damage){
        if(n instanceof CompoundTag tag){
            if(tag.getStringOr("id","").equals(id) && (damage<0 || tag.getCompoundOrEmpty("components").getIntOr("minecraft:damage",0)==damage))
                return tag.getIntOr("count",1);
            int total=0;for(var entry:tag.entrySet())total+=count(entry.getValue(),id,damage);return total;
        }
        if(n instanceof ListTag list){int total=0;for(var entry:list)total+=count(entry,id,damage);return total;}
        return 0;
    }
    static void check(JsonObject observed,String name,CompoundTag tile,String item,int expected,int damage){
        int amount=count(tile,"minecraft:"+item,damage);
        if(amount!=expected)throw new AssertionError(name+" "+amount+" != "+expected+" "+tile);
        observed.addProperty(name,amount);
    }
    public static void main(String[] args)throws Exception{
        var world=Path.of(args[0]);var result=new JsonObject();var blocks=new JsonObject();
        var drawer=tile(world,17,201,10);
        if(!drawer.getStringOr("id","").startsWith("storagedrawers:"))throw new AssertionError(drawer);
        var physical=drawer.getListOrEmpty("Drawers");
        if(physical.size()!=1 || ((CompoundTag)physical.getFirst()).getIntOr("Count",-1)!=57)
            throw new AssertionError("Drawer backing count "+physical);
        var stored=((CompoundTag)physical.getFirst()).getCompoundOrEmpty("Item");
        if(!stored.getStringOr("id","").equals("minecraft:amethyst_shard"))throw new AssertionError(stored);
        blocks.addProperty("drawerShards",57);
        var barrel=tile(world,26,201,10);
        check(blocks,"barrelShards",barrel,"amethyst_shard",32,-1);
        check(blocks,"barrelFiller",barrel,"cobblestone",26*64,-1);
        for(int x:new int[]{19,20,25}){
            var network=tile(world,x,201,10);
            String id=network.getStringOr("id","");
            if(!id.equals(x==19?"storagedrawers:controller":"toms_storage:inventory_connector"))
                throw new AssertionError("Missing network port at "+x+": "+id);
            check(blocks,"port"+x,network,"amethyst_shard",0,-1);
        }
        String unrelated=SavedWorld.block(world,29,201,13);
        String cable=SavedWorld.block(world,18,201,10);
        if(!"minecraft:air".equals(unrelated) || !"storagedrawers:oak_trim".equals(cable))
            throw new AssertionError("Saved topology "+unrelated+" "+cable);
        blocks.addProperty("unrelatedAfterMining",unrelated);blocks.addProperty("restoredLink",cable);
        result.add("blocks",blocks);var players=new JsonObject();
        for(var name:List.of("VolumeA","VolumeB")){
            var uuid=UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(StandardCharsets.UTF_8));
            var n=NbtIo.readCompressed(world.resolve("players/data/"+uuid+".dat"),NbtAccounter.defaultQuota());
            var bag=new JsonObject();
            for(var tag:n.getListOrEmpty("Inventory")){
                var item=(CompoundTag)tag;int slot=item.getByte("Slot").orElseThrow();
                if(slot>=100 && slot<=103)slot=36+slot-100;else if(slot==-106)slot=40;
                bag.addProperty(Integer.toString(slot),item.getString("id").orElseThrow()+"*"+item.getIntOr("count",1)+"@"+item.getCompoundOrEmpty("components").getIntOr("minecraft:damage",0));
            }
            var equipment=n.getCompoundOrEmpty("equipment");
            var slots=Map.of("feet","36","legs","37","chest","38","head","39","offhand","40");
            for(var entry:slots.entrySet())equipment.getCompound(entry.getKey()).ifPresent(item->{
                if(item.contains("id"))bag.addProperty(entry.getValue(),item.getString("id").orElseThrow()+"*"+item.getIntOr("count",1)+"@"+item.getCompoundOrEmpty("components").getIntOr("minecraft:damage",0));
            });
            players.add(name,bag);
        }
        result.add("bags",players);Files.writeString(Path.of(args[1]),result.toString(),StandardCharsets.UTF_8);
    }
}
