package net.minecraftforge.fml.loading;
import net.minecraftforge.api.distmarker.Dist;
public final class FMLLoader {
    private static Dist dist = Dist.DEDICATED_SERVER;
    public static void setSide(String side) {
        dist = side.equals("CLIENT") ? Dist.CLIENT : Dist.DEDICATED_SERVER;
    }
    public static Dist getDist() {
        return dist;
    }
    public static java.nio.file.Path getGamePath(){return FMLPaths.GAMEDIR.get();}
    private static final VersionInfo VERSION=new VersionInfo(net.minecraftforge.versions.forge.ForgeVersion.getVersion(),
        net.minecraftforge.versions.mcp.MCPVersion.getMCVersion(),net.minecraftforge.versions.mcp.MCPVersion.getMCPVersion(),"net.minecraftforge");
    public static VersionInfo versionInfo(){return VERSION;}
    public static boolean isProduction() {
        return true;
    }
}
