import java.lang.classfile.*;
import java.util.*;
import java.util.jar.*;
class ConfigOverloads {
    static Map<String,String> surface(String path)throws Exception{
        try(var jar=new JarFile(path)){
            var e=jar.getJarEntry("net/minecraftforge/common/ForgeConfigSpec$Builder.class");
            ClassModel c;try(var in=jar.getInputStream(e)){c=ClassFile.of().parse(in.readAllBytes());}
            var result=new TreeMap<String,String>();
            for(var m:c.methods()){
                String name=m.methodName().stringValue();
                if((m.flags().flagsMask()&ClassFile.ACC_PUBLIC)!=0 && name.startsWith("define"))
                    result.put(name+m.methodType().stringValue(),name);
            }
            return result;
        }
    }
    public static void main(String[] args)throws Exception{
        var expected=surface(args[0]);var actual=surface(args[1]);var missing=new TreeSet<>(expected.keySet());missing.removeAll(actual.keySet());
        if(!missing.isEmpty())throw new AssertionError(missing);
        System.out.println("Forge SDK public Builder.define* descriptors matched "+expected.size()+"/"+expected.size());
        expected.values().stream().collect(java.util.stream.Collectors.groupingBy(n->n,TreeMap::new,java.util.stream.Collectors.counting())).forEach((k,v)->System.out.println(k+" "+v));
    }
}
