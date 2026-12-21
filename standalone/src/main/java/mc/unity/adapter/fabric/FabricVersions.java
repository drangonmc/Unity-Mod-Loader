package mc.unity.adapter.fabric;

import java.io.IOException;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

public final class FabricVersions {
    private FabricVersions() {}
    public static boolean matches(String actual,String range) throws IOException {
        try {
            Version version=Version.parse(actual);
            // Internally the metadata reader joins JSON alternatives with ||.
            boolean matched=false;
            for(String alternative:range.split("\\|\\|",-1)){
                if(alternative.isBlank())throw new IOException("Empty Fabric version alternative");
                matched |= VersionPredicate.parse(alternative.strip()).test(version);
            }
            return matched;
        } catch(VersionParsingException ex){throw new IOException("Invalid Fabric version or predicate: "+actual+" / "+range,ex);}
    }
    public static void check(String actual,String range) throws IOException {
        if(!matches(actual,range))throw new IOException("Version "+actual+" does not satisfy Fabric constraint "+range);
    }
    static int compare(String a,String b)throws IOException {
        try{return Version.parse(a).compareTo(Version.parse(b));}
        catch(VersionParsingException ex){throw new IOException("Invalid Fabric version",ex);}
    }
}
