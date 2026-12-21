package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.file.Path;
import java.util.*;
import java.util.jar.JarFile;

/** Verify every declared 26.2 block-phase insertion and its transformed stack maps. */
public final class BlockStageCheck {
    public static void main(String[] args)throws Exception {
        var resolver=ClassHierarchyResolver.ofResourceParsing(BlockStageCheck.class.getClassLoader()).cached();
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(resolver));
        var plan=new TransformPlan();
        BlockStagePatches.add(plan);
        PortalPatches.add(plan);
        var counts=new TreeMap<String,Integer>();
        try(var game=new JarFile(args[0])){
            var output=plan.build(game,cf);
            for(var entry:output.entrySet()){
                var errors=cf.verify(entry.getValue());
                if(!errors.isEmpty())throw new AssertionError(entry.getKey()+": "+errors);
                for(var method:cf.parse(entry.getValue()).methods()){
                    if(method.code().isEmpty())continue;
                    for(var e:method.code().get())if(e instanceof InvokeInstruction call &&
                            call.owner().asInternalName().equals("mc/unity/runtime/BlockStages")){
                        counts.merge(call.name().stringValue(),1,Integer::sum);
                    }
                }
            }
            System.out.println("PASS transformed="+output.size()+" "+counts);
        }
    }
}
