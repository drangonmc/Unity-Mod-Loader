package mc.unity.bootstrap;
import java.nio.file.*;
import java.net.URL;
import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.util.*;
import java.util.jar.*;
import mc.unity.adapter.common.PlatformAbi;
/** Inspect the transformed 26.2 class hierarchy for vanilla-owner references used by the publisher. */
public class NativeLinks {
    public static void main(String[] args)throws Exception{
        var engine=Path.of(args[0]);var home=Path.of(args[1]);var vanilla=home.resolve("versions/26.2/26.2.jar");
        var urls=new ArrayList<URL>();urls.add(engine.toUri().toURL());urls.add(vanilla.toUri().toURL());
        try(var paths=Files.walk(home.resolve("libraries"))){for(var p:paths.filter(f->f.toString().endsWith(".jar")).toList())urls.add(p.toUri().toURL());}
        try(var loader=new GameLoader(urls.toArray(URL[]::new),vanilla);var author=new JarFile(args[2])){
            GamePatches.installClient(loader,vanilla);var abi=new PlatformAbi(loader::getResourceAsStream);
            var missing=new TreeSet<String>();var seen=new HashSet<String>();
            for(var entry:author.stream().filter(e->e.getName().endsWith(".class")).toList()){
                try(var in=author.getInputStream(entry)){
                    for(var value:ClassFile.of().parse(in.readAllBytes()).constantPool())if(value instanceof MemberRefEntry ref){
                        var owner=ref.owner().asInternalName();if(!owner.startsWith("net/minecraft/")&&!owner.startsWith("com/mojang/"))continue;
                        var method=ref.name().stringValue();var sig=ref.type().stringValue();String key=owner+"."+method+sig;
                        if(seen.add(key)&&!abi.providesMember(owner,method,sig))missing.add(key);
                    }
                }
            }
            missing.forEach(System.out::println);
            System.out.printf("Inspected %d unique vanilla-owner member references, %d missing%n",seen.size(),missing.size());
            if (!missing.isEmpty()) throw new AssertionError("Missing original-JAR game members");
        }
    }
}
