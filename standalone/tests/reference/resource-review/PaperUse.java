import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

class PaperUse {
    public static void main(String[] args) throws Exception {
        var owners=Set.of("org/bukkit/Chunk","org/bukkit/Registry");
        var usages=new TreeMap<String,Set<String>>();
        try(var files=Files.list(Path.of(args[0]))){
            for(var file:files.filter(p->p.toString().endsWith(".jar")).toList())try(var jar=new JarFile(file.toFile())){
                for(var entry:jar.versionedStream().filter(e->e.getName().endsWith(".class")).toList())try(var in=jar.getInputStream(entry)){
                    for(var constant:ClassFile.of().parse(in.readAllBytes()).constantPool())
                        if(constant instanceof MemberRefEntry ref && owners.contains(ref.owner().asInternalName())){
                            String id=ref.owner().asInternalName()+"."+ref.name().stringValue()+ref.type().stringValue();
                            usages.computeIfAbsent(id,x->new TreeSet<>()).add(file.getFileName().toString());
                        }
                }
            }
        }
        usages.entrySet().stream().sorted(Comparator.<Map.Entry<String,Set<String>>>comparingInt(e->-e.getValue().size()).thenComparing(Map.Entry::getKey))
                .forEach(e->System.out.println(e.getValue().size()+"\t"+e.getKey()+"\t"+String.join(",",e.getValue())));
    }
}
