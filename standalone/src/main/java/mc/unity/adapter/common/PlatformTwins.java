package mc.unity.adapter.common;

import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.jar.JarFile;
import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.Utf8Entry;

/** Select one embedded platform variant only when the shared SDK and external links agree. */
final class PlatformTwins {
    static int missingSymbols(Path file)throws IOException{
        var abi=new PlatformAbi();
        var missing=new HashSet<String>();
        try(var jar=new JarFile(file.toFile(),true)){
            for(var entry:jar.versionedStream().filter(e->e.getName().endsWith(".class")).toList()){
                try(var stream=jar.getInputStream(entry)){
                    abi.verify(ClassFile.of().parse(stream.readAllBytes()),reason->{missing.add(reason);return true;});
                }
            }
        }
        return missing.size();
    }
    static boolean canUse(Path preferred,Path alternate,Collection<Path> consumers)throws IOException{
        try(var first=new JarFile(preferred.toFile(),true);var second=new JarFile(alternate.toFile(),true)){
            var missing=new HashSet<String>();int common=0;
            for(var entry:second.versionedStream().filter(e->!e.isDirectory()).toList()){
                var name=entry.getName();
                var peer=first.getJarEntry(name);
                if(name.endsWith(".class")){
                    if(peer==null){
                        var internal=name.substring(0,name.length()-6);
                        missing.add(internal);missing.add(internal.replace('/','.'));continue;
                    }
                    common++;
                }else if(name.startsWith("META-INF/") || name.endsWith(".mixins.json") && peer==null)continue;
                else if(peer==null)return false;
                try(var a=first.getInputStream(peer);var b=second.getInputStream(entry)){
                    if(!Arrays.equals(a.readAllBytes(),b.readAllBytes()))return false;
                }
            }
            if(common==0)return false;
            for(var path:consumers){
                if(path.equals(alternate)||path.equals(preferred))continue;
                try(var consumer=new JarFile(path.toFile(),true)){
                    for(var entry:consumer.versionedStream().filter(e->e.getName().endsWith(".class")).toList()){
                        try(var in=consumer.getInputStream(entry)){
                            for(var cp:ClassFile.of().parse(in.readAllBytes()).constantPool()){
                                if(cp instanceof Utf8Entry utf){
                                    String value=utf.stringValue();
                                    if(missing.contains(value))return false;
                                    for(int at=value.indexOf('L');at>=0;at=value.indexOf('L',at+1)){
                                        int end=at+1;
                                        while(end<value.length() && (Character.isJavaIdentifierPart(value.charAt(end)) || value.charAt(end)=='/'))end++;
                                        if(end>at+1 && missing.contains(value.substring(at+1,end)))return false;
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return true;
        }
    }
}
