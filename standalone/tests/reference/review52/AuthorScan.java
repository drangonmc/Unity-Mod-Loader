import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;
import java.lang.reflect.Proxy;
import org.objectweb.asm.ClassReader;
import net.neoforged.neoforgespi.language.*;
import net.neoforged.neoforgespi.locating.IModFile;
import net.neoforged.fml.loading.modscan.ModClassVisitor;

/** Compare every annotation and class without initializing any class from an author jar. */
public class AuthorScan {
    static String value(Object o){
        if(o instanceof Map<?,?> map){var fields=new TreeMap<String,String>();map.forEach((k,v)->fields.put(k.toString(),value(v)));return fields.toString();}
        if(o instanceof Collection<?> c)return c.stream().map(AuthorScan::value).toList().toString();
        if(o!=null && o.getClass().isArray()){var list=new ArrayList<String>();for(int i=0;i<java.lang.reflect.Array.getLength(o);i++)list.add(value(java.lang.reflect.Array.get(o,i)));return list.toString();}
        return String.valueOf(o);
    }
    public static void main(String[] args)throws Exception{
        boolean unity=args[0].equals("unity");
        for(int i=1;i<args.length;i++){
            var path=Path.of(args[i]);ModFileScanData data;
            if(unity){
                var loader=AuthorScan.class.getClassLoader();
                var file=Proxy.newProxyInstance(loader,new Class[]{IModFile.class},(p,m,a)->{if(m.getName().equals("getFilePath"))return path;throw new UnsupportedOperationException(m.toString());});
                var info=Proxy.newProxyInstance(loader,new Class[]{IModFileInfo.class},(p,m,a)->{if(m.getName().equals("getFile"))return file;throw new UnsupportedOperationException(m.toString());});
                data=(ModFileScanData)Class.forName("net.neoforged.fml.ModList").getMethod("scan",IModFileInfo.class).invoke(null,info);
                if(data.getIModInfoData().getFirst()!=info)throw new AssertionError("Archive owner");
            }else{
                data=new ModFileScanData();
                try(var jar=new JarFile(path.toFile(),true,JarFile.OPEN_READ,Runtime.version())){
                    for(var entry:jar.versionedStream().filter(e->e.getName().endsWith(".class")&&!e.getName().endsWith("module-info.class")).toList()){
                        var visitor=new ModClassVisitor();
                        try(var in=jar.getInputStream(entry)){new ClassReader(in).accept(visitor,ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);}
                        visitor.buildData(data.getClasses(),data.getAnnotations());
                    }
                }
            }
            var rows=new ArrayList<String>();var plugins=new TreeSet<String>();
            for(var c:data.getClasses())rows.add("C "+c.clazz()+" "+c.parent()+" "+c.interfaces().stream().map(Object::toString).sorted().toList());
            for(var a:data.getAnnotations()){
                rows.add("A "+a.annotationType()+" "+a.clazz()+" "+a.memberName()+" "+a.targetType()+" "+value(a.annotationData()));
                if(a.annotationType().getClassName().matches(".*(JeiPlugin|WailaPlugin|ForgeVoicechatPlugin)"))plugins.add(a.clazz().getClassName());
            }
            Collections.sort(rows);
            var hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(String.join("\n",rows).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            System.out.println(path.getFileName()+" classes="+data.getClasses().size()+" annotations="+data.getAnnotations().size()+" sha256="+hash+" pluginClasses="+plugins);
        }
    }
}
