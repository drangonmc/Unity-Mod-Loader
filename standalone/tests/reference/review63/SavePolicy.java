package qa.review63;
import java.io.*;
import java.util.zip.GZIPInputStream;
import org.bukkit.NamespacedKey;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class SavePolicy extends JavaPlugin implements Listener {
    private int calls;
    public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler public void onDamage(EntityDamageEvent e) throws IOException {
        var key=new NamespacedKey(this,"counter");
        var tags=e.getEntity().getPersistentDataContainer();
        if (calls++==0){
            tags.set(key,PersistentDataType.INTEGER,39);
            try(var gzip=new GZIPInputStream(new ByteArrayInputStream(tags.serializeToBytes()))){
                if(gzip.read()!=10)throw new AssertionError("Missing compound in GZIP");
            }
        }else if(!Integer.valueOf(39).equals(tags.get(key,PersistentDataType.INTEGER)))throw new AssertionError("PDC round trip");
    }
}
