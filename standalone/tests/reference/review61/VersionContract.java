import java.util.*;
import mc.unity.adapter.common.FmlDescriptor;
import org.apache.maven.artifact.versioning.*;

public final class VersionContract {
    public static void main(String[] args)throws Exception{
        for(String range:List.of("[26.2-,26.3)","[26.2-,26.3),[27,28)","[26.2]","(,26.2]","[26.2.0.0.1,)")){
            var baseline=VersionRange.createFromVersionSpec(range);
            for(String version:List.of("26.1.9","26.2-alpha","26.2","26.2.0","26.2.0.0.1","26.2.1","26.3","27.5")){
                boolean expected=baseline.containsVersion(new DefaultArtifactVersion(version));
                if(FmlDescriptor.inRange(version,range)!=expected)throw new AssertionError(version+" vs "+range);
            }
        }
        System.out.println("40 Maven comparisons passed");
    }
}
