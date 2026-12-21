package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;

final class InventoryRoutePatches {
    private static final ClassDesc HOOK = ClassDesc.of("mc.unity.adapter.forge.InventoryRoutes");
    private static final String POS = "Lnet/minecraft/core/BlockPos;", LEVEL = "Lnet/minecraft/world/level/Level;";
    private static final String STATE = "Lnet/minecraft/world/level/block/state/BlockState;";
    private static final String BE = "Lnet/minecraft/world/level/block/entity/BlockEntity;";
    static void add(TransformPlan plan) {
        plan.add("net/minecraft/world/level/Level",TransformPlan.Stage.WORLD, 35,"Inventory routes","block reads",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->
                m.methodName().equalsString("getBlockState") && m.methodType().equalsString("("+POS+")"+STATE) ||
                m.methodName().equalsString("getBlockEntity") && m.methodType().equalsString("("+POS+")"+BE),
                new CodeTransform(){
                    public void atStart(CodeBuilder code) {
                        hits[0]++;
                        code.aload(0).aload(1).invokestatic(HOOK,"read",MethodTypeDesc.ofDescriptor("("+LEVEL+POS+")V"));
                    }
                    public void accept(CodeBuilder code,CodeElement element){code.with(element);}
                }));
            if(hits[0]!=2)throw new IllegalStateException("Changed 26.2 block read entry points");
            return bytes;
        });
        wrap(plan,"net/minecraft/server/level/ServerLevel","tickBlock","net/minecraft/world/level/block/state/BlockState",
            "(Lnet/minecraft/server/level/ServerLevel;"+POS+"Lnet/minecraft/util/RandomSource;)V","scheduled");
        wrap(plan,"net/minecraft/world/level/chunk/LevelChunk$BoundTickingBlockEntity","tick",
            "net/minecraft/world/level/block/entity/BlockEntityTicker","("+LEVEL+POS+STATE+BE+")V","tick");
    }
    private static void wrap(TransformPlan plan,String target,String method,String receiver,String descriptor,String callback) {
        plan.add(target,TransformPlan.Stage.WORLD, 35,"Inventory routes",callback,(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(method),CodeTransform.ofStateful(()->new CodeTransform(){
                private Label begin, end, failed;
                public void atStart(CodeBuilder code){
                    begin=code.newLabel();end=code.newLabel();failed=code.newLabel();
                    // The vanilla block-entity crash reporter catches Throwable around this call.
                    // Restore our scope before the exception reaches that handler.
                    code.exceptionCatchAll(begin,end,failed);
                }
                public void accept(CodeBuilder code,CodeElement e){
                if(e instanceof InvokeInstruction i && i.name().equalsString("tick") && i.owner().asInternalName().equals(receiver)
                        && i.type().equalsString(descriptor)){
                    hits[0]++;
                    int scope=code.allocateLocal(TypeKind.REFERENCE);
                    if(callback.equals("scheduled")){
                        code.aload(0).aload(1).invokestatic(HOOK,"enterScheduled",
                            MethodTypeDesc.ofDescriptor("(Lnet/minecraft/server/level/ServerLevel;"+POS+")Ljava/lang/Object;"));
                    }else{
                        code.dup().invokestatic(HOOK,"enterTicker",MethodTypeDesc.ofDescriptor("("+BE+")Ljava/lang/Object;"));
                    }
                    var leave=MethodTypeDesc.ofDescriptor("(Ljava/lang/Object;)V");
                    var done=code.newLabel();
                    code.astore(scope).labelBinding(begin).with(e).labelBinding(end)
                        .aload(scope).invokestatic(HOOK,"leave",leave).goto_(done)
                        .labelBinding(failed).aload(scope).invokestatic(HOOK,"leave",leave).athrow()
                        .labelBinding(done);
                } else code.with(e);
                }
            })));
            if(hits[0]!=1)throw new IllegalStateException("Changed network discovery tick in "+target);
            return bytes;
        });
    }
}
