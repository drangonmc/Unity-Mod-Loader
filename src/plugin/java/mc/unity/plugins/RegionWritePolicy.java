package mc.unity.plugins;
import java.util.UUID;
import org.bukkit.Location;

/** Actual destination of a WorldEdit mutation. A null actor denotes a system edit. */
@FunctionalInterface
public interface RegionWritePolicy {
    boolean allows(UUID actor, Location location, boolean placing);
}
