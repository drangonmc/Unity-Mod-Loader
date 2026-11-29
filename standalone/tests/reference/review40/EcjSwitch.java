package qa.unity40;
import org.bukkit.Material;
public final class EcjSwitch {
    public static int code(Material m){return switch(m){case LEGACY_STONE->1;case STONE->2;default->3;};}
}
