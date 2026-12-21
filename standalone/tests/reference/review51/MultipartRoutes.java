package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.util.*;
import java.util.jar.JarFile;
public class MultipartRoutes {
    public static void main(String[] args)throws Exception {
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(MultipartRoutes.class.getClassLoader()).cached()));
        for(String jar:args){
            boolean client;
            try(var vanilla=new JarFile(jar)){
                client=vanilla.getEntry("net/minecraft/client/Minecraft.class")!=null;
                var plan=new TransformPlan();MultipartPatches.add(plan,client);
                var output=plan.build(vanilla,cf);
                for(var target:Map.of("net/minecraft/world/entity/player/Player","itemAttackInteraction","net/minecraft/world/item/component/KineticWeapon","damageEntities","net/minecraft/server/level/ChunkMap","addEntity").entrySet()){
                    var cls=cf.parse(output.get(target.getKey()));int checks=0,parent=0;
                    for(var md:cls.methods())if(md.methodName().equalsString(target.getValue())){
                        for(var element:md.code().orElseThrow()){
                            if(element instanceof TypeCheckInstruction t){
                                String type=t.type().asInternalName();
                                if(type.endsWith("/EnderDragonPart"))throw new AssertionError(target);
                                if(type.equals("net/neoforged/neoforge/entity/PartEntity"))checks++;
                            }
                            if(element instanceof InvokeInstruction i && i.owner().asInternalName().equals("net/neoforged/neoforge/entity/PartEntity") && i.name().equalsString("getParent"))parent++;
                        }
                    }
                    boolean tracking=target.getValue().equals("addEntity");
                    if(checks!=(tracking?1:2) || parent!=(tracking?0:1))throw new AssertionError(target+" "+checks+"/"+parent);
                    System.out.println((client?"client":"server")+" "+target.getKey()+"."+target.getValue()+" partChecks="+checks+" parentReads="+parent);
                }
            }
        }
    }
}
