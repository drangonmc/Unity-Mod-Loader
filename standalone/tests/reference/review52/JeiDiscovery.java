import java.nio.file.*;
import java.util.*;
import mezz.jei.neoforge.startup.ForgePluginFinder;
import mezz.jei.api.IModPlugin;
/** Invoke the original NeoForge JEI finder in its own JVM (no Fabric JEI classes). */
public class JeiDiscovery {
    public static void main(String[] args)throws Exception{
        var file=Path.of(args[0]);
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        net.minecraftforge.fml.ModList.register("jei","Just Enough Items","","30.42.0.236",file,null,"MIT","");
        net.neoforged.fml.loading.FMLPaths.bind(Path.of(".").toAbsolutePath().normalize());
        var found=ForgePluginFinder.getModPlugins().stream().map(p->p.getClass().getName()).sorted().toList();
        var expected=net.neoforged.fml.ModList.get().getAllScanData().getFirst()
            .getAnnotatedBy(mezz.jei.api.JeiPlugin.class,java.lang.annotation.ElementType.TYPE).map(a->a.clazz().getClassName()).sorted().toList();
        System.out.println("Declared "+expected);
        System.out.println("Constructed "+found);
        if(found.size()==0 || !expected.containsAll(found))throw new AssertionError("No author plugin constructed");
    }
}
