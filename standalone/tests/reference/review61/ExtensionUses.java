import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

public final class ExtensionUses {
    record Family(String owner,String target){}
    static boolean subtype(String name,String target,Map<String,String> parents){
        for(int depth=0;name!=null && depth<128;depth++,name=parents.get(name))if(name.equals(target))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        Map<String,List<Family>> keys=new HashMap<>();
        String[] roots={"world/item/Item","world/level/block/Block","world/item/ItemStack","world/level/block/state/BlockBehaviour$BlockStateBase"};
        try(var f=new JarFile(args[0]);var n=new JarFile(args[1])){
            for(boolean neo:new boolean[]{false,true}){
                var types=neo?List.of("IItemExtension","IBlockExtension","IItemStackExtension","IBlockStateExtension"):
                    List.of("IForgeItem","IForgeBlock","IForgeItemStack","IForgeBlockState");
                for(int i=0;i<4;i++){
                    var owner=(neo?"net/neoforged/neoforge":"net/minecraftforge")+"/common/extensions/"+types.get(i);
                    var jar=neo?n:f;var name=owner+".class";
                    var family=new Family(owner,"net/minecraft/"+roots[i]);
                    try(var in=jar.getInputStream(jar.getJarEntry(name))){
                        for(var m:ClassFile.of().parse(in.readAllBytes()).methods()){
                            if((m.flags().flagsMask()&(ClassFile.ACC_STATIC|ClassFile.ACC_PRIVATE))!=0)continue;
                            String key=m.methodName().stringValue()+m.methodType().stringValue();
                            keys.computeIfAbsent(key,k->new ArrayList<>()).add(family);
                        }
                    }
                }
            }
        }
        var vanilla=new HashMap<String,String>();
        try(var game=new JarFile(args[2])){
            for(var e:game.stream().filter(x->x.getName().startsWith("net/minecraft/")&&x.getName().endsWith(".class")).toList()){
                try(var in=game.getInputStream(e)){var c=ClassFile.of().parse(in.readAllBytes());c.superclass().ifPresent(p->vanilla.put(c.thisClass().asInternalName(),p.asInternalName()));}
            }
        }
        boolean sites=args.length>4 && args[4].equals("--calls");
        try(var output=Files.newBufferedWriter(Path.of(args[3]))){
            output.write("jar\tplatform\tkind\tcaller\ttarget\tmember"+(sites?"\tsdkOwner\tcount":"")+"\n");
            for(int i=sites?5:4;i<args.length;i++)try(var j=new JarFile(args[i])){
                String platform=j.getJarEntry("META-INF/neoforge.mods.toml")!=null?"neoforge":j.getJarEntry("META-INF/mods.toml")!=null?"forge":"other";
                if(platform.equals("other"))continue;
                var models=new ArrayList<ClassModel>();var parents=new HashMap<>(vanilla);
                for(var e:j.versionedStream().filter(x->x.getName().endsWith(".class")).toList())try(var in=j.getInputStream(e)){
                    var c=ClassFile.of().parse(in.readAllBytes());models.add(c);
                    c.superclass().ifPresent(p->parents.put(c.thisClass().asInternalName(),p.asInternalName()));
                }
                var rows=new TreeSet<String>();
                for(var c:models){
                    String caller=c.thisClass().asInternalName();
                    for(var m:c.methods()){
                        var sig=m.methodName().stringValue()+m.methodType().stringValue();
                        if(sites){
                            String prefix=platform.equals("forge")?"net/minecraftforge/":"net/neoforged/";
                            for(var family:keys.getOrDefault(sig,List.of()))if(family.owner().startsWith(prefix)
                                && (m.flags().flagsMask()&(ClassFile.ACC_STATIC|ClassFile.ACC_PRIVATE))==0 && subtype(caller,family.target(),parents))
                                rows.add("override\t"+caller+"\t"+caller+"\t"+sig+"\t"+family.owner()+"\t1");
                            if(m.code().isPresent()){
                                var counts=new TreeMap<String,Integer>();
                                for(var elem:m.code().get())if(elem instanceof java.lang.classfile.instruction.InvokeInstruction call){
                                    String target=call.owner().asInternalName(),member=call.name().stringValue()+call.type().stringValue();
                                    for(var family:keys.getOrDefault(member,List.of()))if(family.owner().equals(target) ||
                                        family.owner().startsWith(prefix) && subtype(target,family.target(),parents))
                                        counts.merge("invoke\t"+caller+"."+sig+"\t"+target+"\t"+member+"\t"+family.owner(),1,Integer::sum);
                                }
                                counts.forEach((key,count)->rows.add(key+"\t"+count));
                            }
                            continue;
                        }
                        if(keys.getOrDefault(sig,List.of()).stream().anyMatch(g->g.owner().startsWith(platform.equals("forge")?"net/minecraftforge/":"net/neoforged/") && subtype(caller,g.target(),parents)))
                            rows.add("override\t"+caller+"\t"+caller+"\t"+sig);
                    }
                    if(sites)continue;
                    for(var entry:c.constantPool())if(entry instanceof MemberRefEntry ref){
                        var sig=ref.name().stringValue()+ref.type().stringValue();String owner=ref.owner().asInternalName();
                        if(keys.getOrDefault(sig,List.of()).stream().anyMatch(g->owner.equals(g.owner()) || g.owner().startsWith(platform.equals("forge")?"net/minecraftforge/":"net/neoforged/") && subtype(owner,g.target(),parents)))
                            rows.add("reference\t"+caller+"\t"+owner+"\t"+sig);
                    }
                }
                for(var row:rows)output.write(Path.of(j.getName()).getFileName()+"\t"+platform+"\t"+row+"\n");
            }
        }
    }
}
