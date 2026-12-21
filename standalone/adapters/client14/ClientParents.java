import java.io.*;
import java.lang.classfile.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;

/** Write only declarations of vanilla client ancestors of the supplied platform API classes. */
class ClientParents {
    private static boolean client(String n){return n.startsWith("net/minecraft/client/") || n.startsWith("com/mojang/blaze3d/");}
    private static List<String> parents(ClassModel m){
        var result=new ArrayList<String>();m.superclass().ifPresent(x->result.add(x.asInternalName()));
        m.interfaces().forEach(x->result.add(x.asInternalName()));return result;
    }
    public static void main(String[] args)throws Exception{
        var source=Path.of(args[1]);
        if(!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(source))).equals("2dc72797acbc1b63fc16a11c4ac393605f453754"))throw new IOException("Expected official MC 26.2 client");
        var queue=new ArrayDeque<String>();var seen=new HashSet<String>();var lines=new TreeSet<String>();var cf=ClassFile.of();
        try(var api=new JarFile(args[0]);var vanilla=new JarFile(source.toFile())){
            for(var e:Collections.list(api.entries())){
                var n=e.getName();if(!n.endsWith(".class") || !(n.startsWith("net/neoforged/")||n.startsWith("net/minecraftforge/")||n.startsWith("net/fabricmc/")))continue;
                try(var in=api.getInputStream(e)){parents(cf.parse(in.readAllBytes())).stream().filter(ClientParents::client).forEach(queue::add);}
            }
            // Full Fabric modules are nested in the baseline. Include only parents of exported
            // platform classes. No client definition or member is inferred from an author JAR.
            var index=api.getJarEntry("META-INF/unity/baseline/exports.tsv");
            if(index!=null)try(var input=new BufferedReader(new InputStreamReader(api.getInputStream(index),java.nio.charset.StandardCharsets.UTF_8))){
                for(var line:input.lines().toList()){
                    var fields=line.split("\t",-1);
                    if(fields.length==3 && fields[0].startsWith("net/fabricmc/fabric/api/"))
                        Arrays.stream(fields[2].split(",")).filter(ClientParents::client).forEach(queue::add);
                }
            }
            while(!queue.isEmpty()){
                String n=queue.removeFirst();if(!seen.add(n))continue;
                var e=vanilla.getJarEntry(n+".class");if(e==null)throw new IOException(n);
                ClassModel m;try(var in=vanilla.getInputStream(e)){m=cf.parse(in.readAllBytes());}
                var ps=parents(m);lines.add(n+"\tparents\t"+String.join(",",ps));ps.stream().filter(ClientParents::client).forEach(queue::add);
                for(var f:m.fields())if((f.flags().flagsMask()&5)!=0)lines.add(n+"\tmember\t"+f.fieldName().stringValue()+":"+f.fieldType().stringValue());
                for(var f:m.methods())if((f.flags().flagsMask()&5)!=0 && !f.methodName().stringValue().startsWith("<"))lines.add(n+"\tmember\t"+f.methodName().stringValue()+":"+f.methodType().stringValue());
            }
        }
        Files.writeString(Path.of(args[2]),String.join("\n",lines)+"\n");System.out.println(seen.size()+" client ancestor types / "+lines.size()+" declarations");
    }
}
