package net.minecraftforge.fml.loading;
import net.minecraftforge.fml.loading.moddiscovery.*;
public final class LoadingModList {
    private static final LoadingModList INSTANCE=new LoadingModList();
    public static LoadingModList get(){return INSTANCE;}
    public ModFileInfo getModFileById(String id){var f=net.minecraftforge.fml.ModList.getModFileById(id);return f==null?null:new ModFileInfo(f);}
    public java.util.List<ModFileInfo> getModFiles(){return net.minecraftforge.fml.ModList.getModFiles().stream().map(ModFileInfo::new).toList();}
    public java.util.List<ModInfo> getMods(){return net.minecraftforge.fml.ModList.getMods().stream().map(m->new ModInfo(m,getModFileById(m.getModId()))).toList();}
}
