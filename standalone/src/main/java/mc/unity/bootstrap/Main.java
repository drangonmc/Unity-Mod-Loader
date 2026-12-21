package mc.unity.bootstrap;

import java.lang.reflect.InvocationTargetException;
import java.net.*;
import java.nio.file.*;
import java.util.*;

public final class Main {
    public static final String VERSION = "0.7.2-Beta";
    public static void main(String[] args) throws Throwable {
        try{launch(args);}catch(Throwable failure){
            if(!(failure instanceof VirtualMachineError) && !(failure instanceof ThreadDeath))Diagnostics.failure(Path.of("."),failure);
            throw failure;
        }
    }
    private static Path optionPath(String[] args,int index){
        if(index==args.length || args[index].isBlank() || args[index].startsWith("--"))
            throw new IllegalArgumentException("Expected a path after "+args[index-1]);
        Path value=Path.of(args[index]);
        return value.isAbsolute()?value:Path.of(System.getProperty("mc.unity.argumentBase",".")).resolve(value).normalize();
    }
    public static String buildId(){return Identity.FINGERPRINT;}
    private static final class Identity {static final String FINGERPRINT=readBuildId();}
    private static String readBuildId(){
        try{
            var path=Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if(Files.isRegularFile(path))return VanillaBundle.hash(path).substring(0,16);
        }catch(Exception ignored){}
        return "development";
    }
    private static void launch(String[] args) throws Throwable {
        RuntimeLibraries.verify();
        if(args.length==1 && args[0].equals("--diagnose")){
            System.out.println(Diagnostics.write(Path.of("."),null,null));return;
        }
        if (args.length > 0 && args[0].equals("--client-home")) {
            if (args.length < 2)
                throw new IllegalArgumentException("Expected an installed vanilla launcher root");
            ClientEntry.launch(Path.of(args[1]), Arrays.copyOfRange(args, 2, args.length));
            return;
        }
        if (args.length == 2 && args[0].equals("--install-client")) {
            ClientEntry.installProfile(Path.of(args[1]));
            return;
        }
        Path cache = Path.of(".unity-runtime", "26.2"), bundle = null;
        boolean prepareOnly = false;
        var gameArgs = new ArrayList<String>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--server-jar" -> bundle = optionPath(args, ++i);
                case "--runtime-dir" -> cache = optionPath(args, ++i);
                case "--prepare-only" -> prepareOnly = true;
                default -> gameArgs.add(args[i]);
            }
        }
        var runtime = VanillaBundle.prepare(cache, bundle);
        if (prepareOnly)
            return;
        var urls = new ArrayList<URL>();
        urls.add(
            Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toUri().toURL());
        urls.add(runtime.game().toUri().toURL());
        for (Path lib : runtime.libraries()) urls.add(lib.toUri().toURL());
        var launchArgs = gameArgs.toArray(String[]::new);
        var loader = new GameLoader(urls.toArray(URL[] ::new), runtime.game(), launchArgs);
        var previous = Thread.currentThread().getContextClassLoader();
        try (loader) {
            Thread.currentThread().setContextClassLoader(loader);
            GamePatches.install(loader, runtime.game());
            loader.mixins(Path.of(".").toAbsolutePath().normalize(), false);
            System.out.println("[Unity] " + VERSION + " build " + buildId()
                + " standalone | Minecraft 26.2 | Mojang libraries: " + runtime.libraries().size());
            try {
                Class.forName("mc.unity.runtime.Dedicated", true, loader)
                    .getMethod("launch", String[].class)
                    .invoke(null, (Object) launchArgs);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }
}
