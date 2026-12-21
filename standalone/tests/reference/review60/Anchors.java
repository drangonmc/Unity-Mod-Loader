package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.util.jar.JarFile;

/** Count the original gamerule reads and downstream event hooks in the real patched 26.2 classes. */
public final class Anchors {
    public static void main(String[] args)throws Exception{
        var plan=new TransformPlan();
        GameplayHooks60.add(plan);
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(Anchors.class.getClassLoader()).cached()));
        try(var jar=new JarFile(args[0])){
            int total=0;
            for(var row:plan.build(jar,cf).entrySet()){
                int calls=0,reads=0;
                for(var method:cf.parse(row.getValue()).methods()){
                    if(method.code().isEmpty())continue;
                    for(var el:method.code().get()){
                        if(el instanceof FieldInstruction f && f.owner().asInternalName().equals("net/minecraft/world/level/gamerules/GameRules")
                                && f.name().equalsString("MOB_GRIEFING"))reads++;
                        if(el instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/neoforged/neoforge/event/EventHooks")
                                && call.name().equalsString("unityMobGriefing"))calls++;
                    }
                }
                if(calls!=reads)throw new AssertionError(row.getKey()+": "+reads+" reads, "+calls+" events");
                if(calls>0){System.out.println(row.getKey()+" "+calls);total+=calls;}
            }
            if(total!=40)throw new AssertionError("expected 40 rule checks, got "+total);
        }
    }
}
