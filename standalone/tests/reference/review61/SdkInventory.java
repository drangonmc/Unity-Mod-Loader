import java.io.*;
import java.lang.classfile.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;

/** Independent of the author corpus. Compare exported declarations without defining third-party classes. */
public class SdkInventory {
    record Member(String key,int flags){}
    record Type(String name,int flags,List<String> parents,List<Member> members){}
    static final int VISIBLE=ClassFile.ACC_PUBLIC|ClassFile.ACC_PROTECTED;
    static final int KIND=ClassFile.ACC_INTERFACE|ClassFile.ACC_ANNOTATION|ClassFile.ACC_ENUM;
    static void read(Path jar,Map<String,Type> into,boolean implementation)throws Exception{
        try(var archive=new JarFile(jar.toFile(),true,JarFile.OPEN_READ,Runtime.version())){
            for(var entry:archive.versionedStream().filter(e->e.getName().endsWith(".class")).toList()){
                if(!entry.getName().startsWith("net/minecraftforge/")&&!entry.getName().startsWith("net/neoforged/") && !(implementation && entry.getName().startsWith("mc/unity/")))continue;
                ClassModel m;
                try(var stream=archive.getInputStream(entry)){m=ClassFile.of().parse(stream.readAllBytes());}
                String name=m.thisClass().asInternalName();
                var parents=new ArrayList<String>();
                m.superclass().ifPresent(c->parents.add(c.asInternalName()));
                m.interfaces().forEach(c->parents.add(c.asInternalName()));
                var members=new ArrayList<Member>();
                m.fields().forEach(f->members.add(new Member("F "+f.fieldName().stringValue()+" "+f.fieldType().stringValue(),f.flags().flagsMask())));
                m.methods().forEach(f->members.add(new Member("M "+f.methodName().stringValue()+f.methodType().stringValue(),f.flags().flagsMask())));
                var t=new Type(name,m.flags().flagsMask(),parents,members);
                var old=into.putIfAbsent(name,t);
                if(old!=null && !old.equals(t))throw new IOException("Conflicting SDK declarations for "+name);
            }
        }
    }
    static boolean has(Map<String,Type> provided,String owner,Member wanted,Set<String> seen){
        var t=provided.get(owner);
        if(t==null||!seen.add(owner))return false;
        for(var m:t.members())if(m.key().equals(wanted.key())){
            int access=(wanted.flags()&ClassFile.ACC_PUBLIC)!=0?ClassFile.ACC_PUBLIC:VISIBLE;
            return (m.flags()&access)!=0 && ((m.flags()^wanted.flags())&ClassFile.ACC_STATIC)==0;
        }
        if(wanted.key().startsWith("M <init>"))return false;
        return t.parents().stream().anyMatch(n->has(provided,n,wanted,seen));
    }
    public static void main(String[] args)throws Exception{
        Path output=Path.of(args[0]);Files.createDirectories(output);
        var provided=new TreeMap<String,Type>();read(Path.of(args[1]),provided,true);
        var sdk=new TreeMap<String,Type>();
        try(var pins=Files.newBufferedWriter(output.resolve("sdk-inputs.tsv"),StandardCharsets.UTF_8)){
            for(int i=1;i<args.length;i++){
                var path=Path.of(args[i]);
                pins.write(path.getFileName()+"\t"+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))+"\n");
                if(i>1)read(path,sdk,false);
            }
        }
        try(var out=Files.newBufferedWriter(output.resolve("sdk-symbols.tsv"),StandardCharsets.UTF_8)){
            out.write("platform\towner\tdeclaration\tmatched\n");
            for(var t:sdk.values()){
                if((t.flags()&VISIBLE)==0||t.name().endsWith("package-info"))continue;
                var found=provided.get(t.name());
                var matched=found!=null && (found.flags()&VISIBLE)!=0 && ((found.flags()^t.flags())&KIND)==0;
                var prefix=(t.name().startsWith("net/neoforged/")?"neoforge":"forge")+"\t"+t.name()+"\t";
                out.write(prefix+"TYPE\t"+matched+"\n");
                for(var m:t.members())if((m.flags()&VISIBLE)!=0)
                    out.write(prefix+m.key()+"\t"+(matched&&has(provided,t.name(),m,new HashSet<>()))+"\n");
            }
        }
    }
}
