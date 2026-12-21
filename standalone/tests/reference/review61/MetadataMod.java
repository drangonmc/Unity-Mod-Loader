package qa.metadata61;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

@Mod("metadata61")
public final class MetadataMod {
    public MetadataMod(FMLJavaModLoadingContext context){
        IModInfo info=context.getContainer().getModInfo();
        if(!info.getModId().equals("metadata61")||!Boolean.TRUE.equals(info.getModProperties().get("check"))||
                !info.getConfig().getConfigElement("logoFile").orElseThrow().equals("icon.png")||
                !info.getLogoFile().orElseThrow().equals("icon.png")||info.getLogoBlur()||
                !info.getModURL().orElseThrow().getHost().equals("example.org"))throw new AssertionError("incorrect mod metadata");
        var dependency=info.getDependencies().stream().filter(v->v.getModId().equals("minecraft")).findFirst().orElseThrow();
        if(!dependency.isMandatory()||!dependency.getOwner().getModId().equals(info.getModId())||
             dependency.getOrdering()!=IModInfo.Ordering.NONE||dependency.getSide()!=IModInfo.DependencySide.BOTH||
             !dependency.getVersionRange().containsVersion(new DefaultArtifactVersion("26.2"))||
             dependency.getVersionRange().containsVersion(new DefaultArtifactVersion("26.3")))
            throw new AssertionError("dependency metadata or version range");
        System.out.println("U61 METADATA public ForgeSPI dependencies identity, side, URL, logo and modproperties");
    }
}
