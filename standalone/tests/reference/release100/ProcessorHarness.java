package mc.unity.bootstrap;

import java.nio.file.*;
import java.util.*;
import java.net.URL;

public final class ProcessorHarness {
    public static void main(String[] args)throws Exception{
        var engine=Path.of(args[0]);
        var cache=Path.of(args[1]);
        var vanilla=cache.resolve("versions/26.2/server-26.2.jar");
        var urls=new ArrayList<URL>();urls.add(engine.toUri().toURL());urls.add(vanilla.toUri().toURL());
        try(var files=Files.walk(cache.resolve("libraries"))){
            for(var p:files.filter(x->x.toString().endsWith(".jar")).sorted().toList())urls.add(p.toUri().toURL());
        }
        Path folder=Path.of(args[2]);
        String mode=args[3];
        try(var loader=new GameLoader(urls.toArray(URL[]::new),vanilla)){
            Thread.currentThread().setContextClassLoader(loader);
            try{
                loader.archives(folder,false);
                if(mode.equals("duplicate") || mode.equals("cycle"))throw new AssertionError("bad graph accepted");
                var value=loader.loadClass("qa.fixture.Value");
                int actual=(Integer)value.getMethod("value").invoke(null);
                if(actual!=(mode.equals("active")?42:13))throw new AssertionError("result "+actual);
                if(value!=loader.loadClass("qa.fixture.Value"))throw new AssertionError();
                if(mode.equals("active")){
                    var second=loader.loadClass("qa.fixture.ProcessorProbe$Second");
                    if(second.getField("callbacks").getInt(null)!=1)throw new AssertionError("completion count");
                }
                System.out.println("PASS processor "+mode+" result="+actual);
            }catch(Exception error){
                Throwable root=error;
                while(root.getCause()!=null)root=root.getCause();
                if(!root.toString().contains(mode.equals("cycle")?"ordering cycle":"Duplicate class processor")
                    || !(mode.equals("cycle") || mode.equals("duplicate")))throw error;
                System.out.println("PASS processor "+mode+" refused");
            }finally{Thread.currentThread().setContextClassLoader(ProcessorHarness.class.getClassLoader());}
        }
    }
}
