package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

public final class FabricSignAnchors {
    public static void main(String[] args) throws Exception {
        var plan=new TransformPlan();
        SignPowerPatches.add(plan);
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
            ClassHierarchyResolver.ofResourceParsing(FabricSignAnchors.class.getClassLoader())));
        var calls=new TreeMap<String,Integer>();
        try(var input=new JarFile(args[0])){
            for(var entry:plan.build(input,cf).entrySet()){
                var type=cf.parse(entry.getValue());
                for(var method:type.methods()){
                    if(method.code().isEmpty())continue;
                    for(var op:method.code().get().elementList())
                        if(op instanceof InvokeInstruction call && call.owner().asInternalName().equals("mc/unity/runtime/SignPowerHooks"))
                            calls.merge(call.name().stringValue(),1,Integer::sum);
                }
            }
        }
        System.out.println("SIGN_POWER "+calls);
        if(!calls.equals(Map.of("wire",1,"sign",1,"buttonChange",1,"activate",2,"power",1)))throw new AssertionError(calls);
    }
}
