package mc.unity.bootstrap;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
public class HudChecks {
    public static void main(String[] args)throws Exception{
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(HudChecks.class.getClassLoader())));
        String type="net/minecraft/client/gui/Hud";
        byte[] original;
        try(var jar=new JarFile(args[0]);var stream=jar.getInputStream(jar.getJarEntry(type+".class"))){original=stream.readAllBytes();}
        int[] moved={0};
        var padded=cf.transformClass(cf.parse(original),ClassTransform.transformingMethodBodies(
            m->m.methodName().equalsString("extractRenderState")||m.methodName().equalsString("extractHotbarAndDecorations"),(code,element)->{
                if(element instanceof InvokeInstruction call && call.name().stringValue().startsWith("extract")){moved[0]++;code.nop();}
                code.with(element);
            }));
        if(moved[0]<20)throw new AssertionError("Expected both native HUD methods to move");
        var plan=new TransformPlan();HudOrderPatch.add(plan);
        for(var bytes:List.of(original,padded)){
            var result=plan.buildFrom(Map.of(type,bytes),cf).get(type);
            var failures=cf.verify(result);if(!failures.isEmpty())throw new AssertionError(failures);
        }
        System.out.println("PASS native and padded HUD methods, "+moved[0]+" shifted draw sites");
    }
}
