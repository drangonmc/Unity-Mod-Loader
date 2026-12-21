import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Read closed region and player files without starting the loader. */
final class SavedMining {
    public static void main(String[] args) throws Exception {
        Path world=Path.of(args[0]);
        JsonObject out=new JsonObject(),bags=new JsonObject(),blocks=new JsonObject();
        for(String name:new String[]{"VolumeA","VolumeB"}){
            UUID uuid=UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(StandardCharsets.UTF_8));
            var player=NbtIo.readCompressed(world.resolve("players/data/"+uuid+".dat"),NbtAccounter.defaultQuota());
            var bag=new JsonObject();
            for(var tag:player.getListOrEmpty("Inventory")){
                var item=(CompoundTag)tag;
                String slot=Byte.toString(item.getByteOr("Slot",(byte)-1));
                int damage=item.getCompoundOrEmpty("components").getIntOr("minecraft:damage",0);
                bag.addProperty(slot,item.getString("id").orElseThrow()+"*"+item.getInt("count").orElseThrow()+"@"+damage);
            }
            bags.add(name,bag);
        }
        for(int x=7;x<=9;x++)for(int y=220;y<=222;y++)
            blocks.addProperty(x+","+y+",10",SavedWorld.block(world,x,y,10));
        blocks.addProperty("20,220,10",SavedWorld.block(world,20,220,10));
        blocks.addProperty("8,219,10",SavedWorld.block(world,8,219,10));
        blocks.addProperty("20,219,10",SavedWorld.block(world,20,219,10));
        out.add("bags",bags);out.add("blocks",blocks);
        Files.writeString(Path.of(args[1]),out.toString(),StandardCharsets.UTF_8);
    }
}
