package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.util.*;
import java.util.jar.JarFile;

/** Verify that the original tick invocation remains addressable to later transformers and runs our cleanup first. */
public final class RouteAnchors {
    public static void main(String[] args) throws Exception {
        var plan=new TransformPlan();
        InventoryRoutePatches.add(plan);
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
            ClassHierarchyResolver.ofResourceParsing(RouteAnchors.class.getClassLoader())));
        int checked=0;
        try(var jar=new JarFile(args[0])){
            for(var entry:plan.build(jar,cf).entrySet()){
                String target=entry.getKey();
                String method=target.endsWith("BoundTickingBlockEntity")?"tick":"tickBlock";
                if(target.endsWith("/Level"))continue;
                var body=cf.parse(entry.getValue()).methods().stream()
                    .filter(m->m.methodName().equalsString(method)).findFirst().orElseThrow().code().orElseThrow();
                var code=body.elementList();
                var positions=new IdentityHashMap<Label,Integer>();
                for(int i=0;i<code.size();i++)
                    if(code.get(i) instanceof LabelTarget t)positions.put(t.label(),i);
                int hits=0;
                for(int i=0;i<code.size();i++){
                    if(!(code.get(i) instanceof InvokeInstruction call) || !call.name().equalsString("tick"))continue;
                    int at=i;
                    var first=body.exceptionHandlers().stream()
                        .filter(h->positions.get(h.tryStart())<=at && at<positions.get(h.tryEnd()))
                        .findFirst().orElseThrow();
                    if(first.catchType().isPresent())throw new AssertionError("Vanilla handler precedes scope cleanup");
                    hits++;
                }
                if(hits!=1)throw new AssertionError(target+" tick count "+hits);
                System.out.println(target+" original tick calls protected by cleanup=1");
                checked++;
            }
        }
        if(checked!=2)throw new AssertionError(checked);
    }
}
