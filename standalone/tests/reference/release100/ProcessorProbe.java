package qa.fixture;

import java.util.*;
import net.neoforged.neoforgespi.transformation.*;
import org.objectweb.asm.tree.*;

public final class ProcessorProbe extends SimpleMethodProcessor {
    public ProcessorName name(){return new ProcessorName("test","first");}
    public Set<Target> targets(){return Set.of(new Target("qa.fixture.Value","value","()I"));}
    public void transform(MethodNode method,SimpleTransformationContext context){
        if(context.empty() || context.initialSha256().length!=32)throw new AssertionError();
        var original=(IntInsnNode)method.instructions.getFirst().getNext().getNext();
        if(original.operand!=13)throw new AssertionError("first input");
        original.operand=26;
    }
    public static final class Provider implements ClassProcessorProvider {
        public void createProcessors(Context context,Collector collector){collector.add(new Second());}
    }
    public static class Second implements ClassProcessor {
        private BytecodeProvider provider;
        public static int callbacks;
        public ProcessorName name(){return new ProcessorName("test","second");}
        public Set<ProcessorName> runsAfter(){return Set.of(new ProcessorName("test","first"));}
        public void link(LinkContext context){
            String mode=System.getProperty("fixture.processors","");
            if(!mode.isEmpty())return;
            if(!context.processors().sequencedKeySet().getFirst().path().equals("first"))throw new AssertionError("ordering");
            try{context.processors().clear();throw new AssertionError("mutable link map");}
            catch(UnsupportedOperationException expected){}
            provider=context.bytecodeProvider();
        }
        public boolean handlesClass(SelectionContext c){return c.type().getClassName().equals("qa.fixture.Value");}
        public ComputeFlags processClass(TransformationContext c){
            try{
                byte[] previous=provider.getByteCode("qa.fixture.Value");
                var probe=new ClassNode();new org.objectweb.asm.ClassReader(previous).accept(probe,0);
                for(var node:List.of(probe,c.node())){
                    var method=node.methods.stream().filter(m->m.name.equals("value")).findFirst().orElseThrow();
                    var instruction=(IntInsnNode)method.instructions.getFirst().getNext().getNext();
                    if(instruction.operand!=26)throw new AssertionError("link preview");
                    instruction.operand=42;
                }
            }catch(ClassNotFoundException failure){throw new AssertionError(failure);}
            c.audit("updated","value");
            return ComputeFlags.COMPUTE_MAXS;
        }
        public void afterProcessing(AfterProcessingContext context){callbacks++;}
    }
    public static final class Cycle extends Second {
        public ProcessorName name(){return new ProcessorName("test","cycle");}
        public Set<ProcessorName> runsBefore(){return Set.of(new ProcessorName("test","first"));}
    }
}
