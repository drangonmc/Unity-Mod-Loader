package mc.unity.bootstrap;

import java.nio.file.*;
import java.util.*;
import java.net.URL;
import java.util.jar.JarFile;
import java.lang.classfile.*;

/** Offline patch and frame verification on both vanilla sides. No graphics or game starts. */
public final class BootstrapGate {
    public static void main(String[] args) throws Exception {
        System.setProperty("mc.unity.verifyPatches","true");
        Path engine=Path.of(args[0]),cache=Path.of(args[1]);
        for(boolean client:new boolean[]{false,true}){
            List<Path> game=new ArrayList<>();
            if(client){
                game.add(cache.resolve("client-home/versions/26.2/26.2.jar"));
                try(var paths=Files.walk(cache.resolve("client-home/libraries"))){
                    game.addAll(paths.filter(p->p.toString().endsWith(".jar")).sorted().toList());
                }
            }
            else {
                game.add(cache.resolve("versions/26.2/server-26.2.jar"));
                try(var paths=Files.walk(cache.resolve("libraries"))){
                    game.addAll(paths.filter(p->p.toString().endsWith(".jar")).sorted().toList());
                }
            }
            var urls=new ArrayList<URL>();urls.add(engine.toUri().toURL());
            for(var file:game)urls.add(file.toUri().toURL());
            try(var loader=new GameLoader(urls.toArray(URL[]::new),game.getFirst())){
                if(client)GamePatches.installClient(loader,game.getFirst());
                else GamePatches.install(loader,game.getFirst());
                var field=GameLoader.class.getDeclaredField("patches");
                field.setAccessible(true);
                var patched=(Map<?,?>)field.get(loader);
                if(patched.isEmpty())throw new AssertionError("Empty transform plan");
                System.out.println("BOOTSTRAP_GATE side="+(client?"client":"server")+" classes="+patched.size());
            }
        }
    }
}
