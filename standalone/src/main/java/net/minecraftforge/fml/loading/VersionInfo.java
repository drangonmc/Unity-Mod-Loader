package net.minecraftforge.fml.loading;
public record VersionInfo(String forgeVersion,String mcVersion,String mcpVersion,String forgeGroup){
    public String mcAndForgeVersion(){return mcVersion+"-"+forgeVersion;}
    public String mcAndMCPVersion(){return mcVersion+"-"+mcpVersion;}
}
