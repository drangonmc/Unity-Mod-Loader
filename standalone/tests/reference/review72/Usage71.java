import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/** Count direct symbolic references by distinct original archive, not by bytecode instructions. */
class Usage71 {
    private static final ClassFile cf=ClassFile.of();
    private static final Map<String,Set<String>> calls=new TreeMap<>();
    private static void use(String jar, String owner, String declaration){
        String platform=owner.startsWith("net/minecraftforge/")?"forge":
            owner.startsWith("net/neoforged/")?"neoforge":
            owner.startsWith("net/fabricmc/")?"fabric":
            owner.startsWith("org/bukkit/")||owner.startsWith("io/papermc/")?"paper":null;
        if(platform!=null)calls.computeIfAbsent(platform+"\t"+owner+"\t"+declaration, k->new TreeSet<>()).add(jar);
    }
    public static void main(String[] args)throws Exception{
        var seen=new HashSet<String>();
        for(String path:Files.readAllLines(Path.of(args[0]))){
            var file=Path.of(path);
            String name=file.getFileName().toString();
            if(!seen.add(name))throw new IOException("Duplicate input "+name);
            try(var jar=new JarFile(file.toFile(),true,JarFile.OPEN_READ,Runtime.version())){
                for(var entry:jar.versionedStream().filter(e->e.getName().endsWith(".class")).toList()){
                    try(var input=jar.getInputStream(entry)){
                        var model=cf.parse(input.readAllBytes());
                        for(var constant:model.constantPool()){
                            if(constant instanceof ClassEntry type)use(name,type.asInternalName(),"TYPE");
                            if(constant instanceof MemberRefEntry m){
                                String desc=m.type().stringValue();
                                use(name,m.owner().asInternalName(),m instanceof FieldRefEntry?
                                    "F "+m.name().stringValue()+" "+desc:"M "+m.name().stringValue()+desc);
                            }
                        }
                    }
                }
            }
        }
        try(var out=Files.newBufferedWriter(Path.of(args[1]))){
            out.write("platform\towner\tdeclaration\tarchives\tcallers\n");
            for(var row:calls.entrySet())out.write(row.getKey()+"\t"+row.getValue().size()+"\t"+String.join("|",row.getValue())+"\n");
        }
    }
}
