package net.neoforged.fml.loading;
public final class FMLLoader {
    private static final FMLLoader INSTANCE=new FMLLoader();
    public static FMLLoader getCurrentOrNull(){return INSTANCE;}
    public static FMLLoader getCurrent(){return INSTANCE;}
    public net.neoforged.fml.IBindingsProvider getBindings(){return ()->net.neoforged.neoforge.common.NeoForge.EVENT_BUS;}
    public LoadingModList getLoadingModList(){return LoadingModList.get();}
    public java.nio.file.Path getGameDir(){return net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get();}
    public boolean isProduction(){return true;}
    public net.neoforged.api.distmarker.Dist getDist(){return net.neoforged.fml.loading.FMLEnvironment.getDist();}
}
