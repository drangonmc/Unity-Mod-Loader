package mc.unity.bootstrap;
import java.nio.file.*;
import java.net.URL;
import java.util.*;
/** Run only the publisher's discovery API in the normal Unity class domain. Full startup is a separate check. */
public final class DiscoveryDomain {
    public static void main(String[] args)throws Exception{
        var client=Path.of(args[0]);var urls=new ArrayList<URL>();
        for(int i=2;i<args.length;i++)urls.add(Path.of(args[i]).toUri().toURL());
        var thread=Thread.currentThread();var previous=thread.getContextClassLoader();
        try(var game=new GameLoader(urls.toArray(URL[]::new),client)){
            thread.setContextClassLoader(game);
            Class.forName("JeiDiscovery",true,game).getMethod("main",String[].class).invoke(null,(Object)new String[]{args[1]});
        }finally{thread.setContextClassLoader(previous);}
    }
}
