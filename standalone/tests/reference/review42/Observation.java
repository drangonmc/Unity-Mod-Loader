package qa.unity42;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** Counts only item submissions made by the original author's inventory overlay within a requested sample window. */
public final class Observation {
    private static Map<String,Integer> counts;
    public static void start(){counts=new TreeMap<>();}
    public static Map<String,Integer> stop(){var snapshot=Map.copyOf(counts);counts=null;return snapshot;}
    public static void observe(ItemStack item){
        if(counts!=null && !item.isEmpty() && StackWalker.getInstance().walk(frames->frames.anyMatch(
            frame->frame.getClassName().equals("dlovin.inventoryhud.gui.overlays.InventoryOverlay")))){
            counts.merge(BuiltInRegistries.ITEM.getKey(item.getItem()).toString(),1,Integer::sum);
        }
    }
}
