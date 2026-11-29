package net.minecraftforge.fml.loading;
import java.nio.file.Path;
public enum FMLPaths {
    GAMEDIR(""),
    MODSDIR("mods"),
    CONFIGDIR("config");
    private final String path;
    private static Path game;
    FMLPaths(String path) {
        this.path = path;
    }
    public static void setup(Path root) {
        game = root.toAbsolutePath().normalize();
    }
    public Path get() {
        if(game==null)try{
            var domain=FMLPaths.class.getClassLoader();
            setup((Path)domain.getClass().getMethod("instanceDirectory").invoke(domain));
        }catch(ReflectiveOperationException failure){throw new IllegalStateException("Missing Unity game path",failure);}
        return game.resolve(path);
    }
}
