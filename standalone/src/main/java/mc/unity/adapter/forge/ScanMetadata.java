package mc.unity.adapter.forge;
import java.io.*;
import java.lang.annotation.ElementType;
import java.nio.file.Path;
import java.util.*;
import java.util.jar.JarFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import net.minecraftforge.forgespi.language.*;

public final class ScanMetadata {
    public static ModFileScanData read(Path path,IModFileInfo file){
        var result=new ModFileScanData();result.addModFileInfo(file);
        if(!java.nio.file.Files.isRegularFile(path))return result;
        try(var jar=new JarFile(path.toFile(),true,JarFile.OPEN_READ,Runtime.version())){
            for(var it=jar.versionedStream().iterator();it.hasNext();){
                var entry=it.next();if(!entry.getName().endsWith(".class")||entry.getName().endsWith("module-info.class"))continue;
                var c=new ClassNode();
                try(var in=jar.getInputStream(entry)){new ClassReader(in).accept(c,ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);}
                var type=Type.getObjectType(c.name);var faces=new LinkedHashSet<Type>();c.interfaces.forEach(i->faces.add(Type.getObjectType(i)));
                result.getClasses().add(new ModFileScanData.ClassData(type,c.superName==null?null:Type.getObjectType(c.superName),Set.copyOf(faces)));
                add(result,type,ElementType.TYPE,type.getClassName(),c.visibleAnnotations,c.invisibleAnnotations);
                for(var f:c.fields)add(result,type,ElementType.FIELD,f.name,f.visibleAnnotations,f.invisibleAnnotations);
                for(var m:c.methods)add(result,type,ElementType.METHOD,m.name+m.desc,m.visibleAnnotations,m.invisibleAnnotations);
            }
        }catch(IOException ex){throw new UncheckedIOException("Reading annotations from "+path.getFileName(),ex);}
        return result;
    }
    @SafeVarargs private static void add(ModFileScanData out,Type type,ElementType kind,String name,List<AnnotationNode>... sets){
        for(var set:sets)if(set!=null)for(var a:set)out.getAnnotations().add(new ModFileScanData.AnnotationData(Type.getType(a.desc),kind,type,name,values(a)));
    }
    private static Map<String,Object> values(AnnotationNode n){
        var values=new LinkedHashMap<String,Object>();if(n.values!=null)for(int i=0;i<n.values.size();i+=2)values.put((String)n.values.get(i),convert(n.values.get(i+1)));return Map.copyOf(values);
    }
    private static Object convert(Object v){
        if(v instanceof String[] e)return new ModFileScanData.EnumData(Type.getType(e[0]),e[1]);
        if(v instanceof AnnotationNode a)return values(a);
        if(v instanceof List<?> list)return list.stream().map(ScanMetadata::convert).toList();return v;
    }
}
