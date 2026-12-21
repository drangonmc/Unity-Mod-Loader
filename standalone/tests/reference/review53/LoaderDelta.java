import java.nio.file.*;
import java.lang.classfile.*;
import java.util.*;
import java.util.jar.*;
/** Compare public binary signatures without initializing any upstream implementation. */
public class LoaderDelta {
    static Set<String> read(Path jar)throws Exception{
        var api=new TreeSet<String>();
        try(var z=new JarFile(jar.toFile())){
            for(var e:z.stream().filter(v->v.getName().startsWith("net/fabricmc/loader/api/")&&v.getName().endsWith(".class")).toList()){
                ClassModel c;try(var in=z.getInputStream(e)){c=ClassFile.of().parse(in.readAllBytes());}
                if((c.flags().flagsMask()&1)==0)continue;String name=c.thisClass().asInternalName();api.add(name);
                for(var m:c.methods())if((m.flags().flagsMask()&5)!=0)api.add(name+"."+m.methodName().stringValue()+m.methodType().stringValue());
                for(var f:c.fields())if((f.flags().flagsMask()&5)!=0)api.add(name+"."+f.fieldName().stringValue()+":"+f.fieldType().stringValue());
            }
        }return api;
    }
    public static void main(String[] args)throws Exception{
        var old=read(Path.of(args[0]));var current=read(Path.of(args[1]));var added=new TreeSet<>(current);added.removeAll(old);
        var removed=new TreeSet<>(old);removed.removeAll(current);
        System.out.println("Official public/protected class and member signatures: "+old.size()+" -> "+current.size());
        added.forEach(s->System.out.println("+ "+s));removed.forEach(s->System.out.println("- "+s));
    }
}
