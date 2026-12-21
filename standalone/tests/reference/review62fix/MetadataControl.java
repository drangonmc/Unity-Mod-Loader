import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
public class MetadataControl {
    public static void main(String[] args) throws Exception {
        for(String[] pair:new String[][]{{"0.3.0","^0.2.0"},{"0.0.6","^0.0.3"},{"1.4.0","~1"},
                {"26.2.1",">=26.2 <26.3"},{"2.0.0","1.x"},{"0.2.3-beta.1",">=0.2.3-beta.1"}}) {
            boolean matches=args.length==0 ? VersionPredicate.parse(pair[1]).test(Version.parse(pair[0])) :
                (boolean)Class.forName("mc.unity.adapter.fabric.FabricVersions").getMethod("matches",String.class,String.class).invoke(null,(Object[])pair);
            System.out.println(pair[0]+"\t"+pair[1]+"\t"+matches);
        }
    }
}
