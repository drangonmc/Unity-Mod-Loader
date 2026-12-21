import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/** Find symbolic links in the upstream SDKs that require more than the original Minecraft classes. */
public final class GameLinkage {
    record Kind(Set<String> fields,Set<String> methods,List<String> parents){}
    static final List<JarFile> games=new ArrayList<>();
    static final Map<String,Kind> cache=new HashMap<>();
    static Kind kind(String owner)throws IOException{
        if(cache.containsKey(owner))return cache.get(owner);
        var fields=new HashSet<String>();var methods=new HashSet<String>();var parents=new LinkedHashSet<String>();boolean found=false;
        for(var jar:games){
            var entry=jar.getJarEntry(owner+".class");
            if(entry==null)continue;
            try(var in=jar.getInputStream(entry)){
                var m=ClassFile.of().parse(in.readAllBytes());found=true;
                m.fields().forEach(v->fields.add(v.fieldName().stringValue()+" "+v.fieldType().stringValue()));
                m.methods().forEach(v->methods.add(v.methodName().stringValue()+v.methodType().stringValue()));
                m.superclass().ifPresent(p->parents.add(p.asInternalName()));
                m.interfaces().forEach(p->parents.add(p.asInternalName()));
            }
        }
        if(!found && !owner.startsWith("net/minecraft/") && !owner.startsWith("com/mojang/blaze3d/")){
            try(var in=ClassLoader.getPlatformClassLoader().getResourceAsStream(owner+".class")){
                if(in!=null){
                    var m=ClassFile.of().parse(in.readAllBytes());found=true;
                    m.fields().forEach(v->fields.add(v.fieldName().stringValue()+" "+v.fieldType().stringValue()));
                    m.methods().forEach(v->methods.add(v.methodName().stringValue()+v.methodType().stringValue()));
                    m.superclass().ifPresent(p->parents.add(p.asInternalName()));
                    m.interfaces().forEach(p->parents.add(p.asInternalName()));
                }
            }
        }
        var result=found?new Kind(fields,methods,List.copyOf(parents)):null;cache.put(owner,result);
        return result;
    }
    static boolean has(String owner,String signature,boolean field,Set<String> seen)throws IOException{
        if(!seen.add(owner))return false;
        var type=kind(owner);if(type==null)return false;
        if((field?type.fields:type.methods).contains(signature))return true;
        if(signature.startsWith("<init>("))return false;
        for(var parent:type.parents)if(has(parent,signature,field,seen))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        var edges=new TreeMap<String,SortedSet<String>>();
        try{
            for(String p:Files.readAllLines(Path.of(args[0]),StandardCharsets.UTF_8))games.add(new JarFile(p));
            for(int i=2;i<args.length;i++)try(var sdk=new JarFile(args[i])){
                for(var entry:sdk.versionedStream().filter(e->e.getName().endsWith(".class")).toList()){
                    if(!entry.getName().startsWith("net/minecraftforge/")&&!entry.getName().startsWith("net/neoforged/"))continue;
                    try(var in=sdk.getInputStream(entry)){
                        var m=ClassFile.of().parse(in.readAllBytes());
                        for(var cp:m.constantPool()){
                            if(!(cp instanceof MemberRefEntry ref))continue;
                            var owner=ref.owner().asInternalName();
                            if(!owner.startsWith("net/minecraft/")&&!owner.startsWith("com/mojang/blaze3d/"))continue;
                            boolean field=ref instanceof FieldRefEntry;
                            var signature=ref.name().stringValue()+(field?" ":"")+ref.type().stringValue();
                            if(!has(owner,signature,field,new HashSet<>())){
                                var key=(entry.getName().startsWith("net/minecraftforge/")?"forge":"neoforge")+"\t"+owner+"\t"+signature;
                                edges.computeIfAbsent(key,unused->new TreeSet<>()).add(m.thisClass().asInternalName());
                            }
                        }
                    }
                }
            }
            try(var out=Files.newBufferedWriter(Path.of(args[1]),StandardCharsets.UTF_8)){
                out.write("platform\tvanillaOwner\tmember\treferringSdkClasses\n");
                for(var e:edges.entrySet())out.write(e.getKey()+"\t"+String.join(",",e.getValue())+"\n");
            }
        }finally{for(var jar:games)jar.close();}
    }
}
