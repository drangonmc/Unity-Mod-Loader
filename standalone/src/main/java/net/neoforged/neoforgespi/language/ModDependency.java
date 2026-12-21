package net.neoforged.neoforgespi.language;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.net.URL;
import java.util.*;
import net.neoforged.neoforgespi.language.IModInfo.*;
import org.apache.maven.artifact.versioning.VersionRange;

/** One dependency row from the owning descriptor. Never infer REQUIRED from an absent range. */
final class ModDependency implements ModVersion {
    private IModInfo owner;
    private final UnmodifiableConfig row;
    ModDependency(IModInfo owner,UnmodifiableConfig row){this.owner=owner;this.row=row;}
    public String getModId(){return row.get("modId");}
    public VersionRange getVersionRange(){
        return row.<String>getOptional("versionRange").map(MavenVersionAdapter::createFromVersionSpec).orElse(IModInfo.UNBOUNDED);
    }
    public DependencyType getType(){
        return row.<String>getOptional("type").map(t->DependencyType.valueOf(t.toUpperCase(Locale.ROOT)))
            .orElseGet(()->row.getOrElse("mandatory",true)?DependencyType.REQUIRED:DependencyType.OPTIONAL);
    }
    public Optional<String> getReason(){return row.getOptional("reason");}
    public Ordering getOrdering(){return Ordering.valueOf(row.getOrElse("ordering","NONE"));}
    public DependencySide getSide(){return DependencySide.valueOf(row.getOrElse("side","BOTH"));}
    public IModInfo getOwner(){return owner;}
    public void setOwner(IModInfo info){owner=Objects.requireNonNull(info);}
    public Optional<URL> getReferralURL(){
        return row.<String>getOptional("referralUrl").map(net.neoforged.fml.loading.moddiscovery.ModFileInfo::url);
    }
}
