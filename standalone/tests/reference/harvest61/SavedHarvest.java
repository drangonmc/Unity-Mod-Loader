import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.nbt.*;

/** The vanilla NBT reader inspects closed player data and MCA regions independently of the loader. */
final class SavedHarvest {
    public static void main(String[] args)throws Exception{
        Path world=Path.of(args[0]);JsonObject result=new JsonObject(),players=new JsonObject(),blocks=new JsonObject();
        for(String name:new String[]{"VolumeA","VolumeB"}){
            var uuid=UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(StandardCharsets.UTF_8));
            var n=NbtIo.readCompressed(world.resolve("players/data/"+uuid+".dat"),NbtAccounter.defaultQuota());
            JsonObject player=new JsonObject(),bag=new JsonObject(),enchantments=new JsonObject();
            for(var tag:n.getListOrEmpty("Inventory")){
                var item=(CompoundTag)tag;String slot=String.valueOf(item.getByte("Slot").orElseThrow());
                var components=item.getCompoundOrEmpty("components");
                bag.addProperty(slot,item.getString("id").orElseThrow()+"*"+item.getInt("count").orElseThrow()+"@"+components.getIntOr("minecraft:damage",0));
                var enchant=components.getCompoundOrEmpty("minecraft:enchantments");
                if(!enchant.isEmpty()){
                    var values=new JsonObject();
                    for(String key:enchant.keySet())values.addProperty(key,enchant.getInt(key).orElseThrow());
                    enchantments.add(slot,values);
                }
            }
            player.add("bag",bag);player.add("enchantments",enchantments);
            player.addProperty("xp",n.getInt("XpTotal").orElseThrow());player.addProperty("level",n.getInt("XpLevel").orElseThrow());
            players.add(name,player);
        }
        for(int x:new int[]{8,28})for(int y:new int[]{219,220})blocks.addProperty(x+","+y+",10",SavedWorld.block(world,x,y,10));
        blocks.addProperty("17,220,10",SavedWorld.block(world,17,220,10));
        result.add("players",players);result.add("blocks",blocks);Files.writeString(Path.of(args[1]),result.toString(),StandardCharsets.UTF_8);
    }
}
