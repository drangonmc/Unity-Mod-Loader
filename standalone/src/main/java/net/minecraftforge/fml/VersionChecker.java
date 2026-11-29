package net.minecraftforge.fml;
import java.util.Map;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.ComparableVersion;
/** Unity does not contact mod update endpoints during startup. */
public final class VersionChecker {
    public enum Status { PENDING, FAILED, UP_TO_DATE, OUTDATED, AHEAD, BETA, BETA_OUTDATED;
        public boolean isOutdated() { return this == OUTDATED || this == BETA_OUTDATED; }
    }
    public record CheckResult(Status status, ComparableVersion target, Map<ComparableVersion,String> changes, String url) {}
    private static final CheckResult UNCHECKED = new CheckResult(Status.PENDING,null,Map.of(),null);
    public static CheckResult getResult(IModInfo info) { return UNCHECKED; }
}
