package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.constant.*;
import java.util.ArrayList;
final class InventoryPatches {
    static void add(TransformPlan plan) {
        String block = "net/minecraft/world/level/block/entity/BlockEntity";
        var type = ClassDesc.ofInternalName(block);
        var caps = ClassDesc.of("mc.unity.adapter.forge.InventoryCaps");
        var noArgs = MethodTypeDesc.of(ConstantDescs.CD_void);
        plan.add(block, TransformPlan.Stage.CONTENT, 10, "Forge item capability", "block entity lifetime", (cf, model) -> {
            int[] hits = {0};
            var patch =
                ClassTransform
                    .transformingMethodBodies(
                        m
                        -> m.methodName().equalsString("setRemoved") && m.methodType().equalsString("()V"),
                        (b, e) -> {
                            if (e instanceof Instruction i && i.opcode() == Opcode.RETURN) {
                                var done = b.newLabel();
                                b.aload(0)
                                    .getfield(type, "unity$items", caps)
                                    .ifnull(done)
                                    .aload(0)
                                    .getfield(type, "unity$items", caps)
                                    .invokevirtual(caps, "invalidate", noArgs)
                                    .aload(0)
                                    .aconst_null()
                                    .putfield(type, "unity$items", caps)
                                    .labelBinding(done);
                                hits[0]++;
                            }
                            b.with(e);
                        })
                    .andThen(ClassTransform.endHandler(b -> {
                        var faces = new ArrayList<ClassDesc>();
                        model.interfaces().forEach(f -> faces.add(f.asSymbol()));
                        faces.add(ClassDesc.of("mc.unity.adapter.forge.InventoryCaps$Owner"));
                        b.withInterfaceSymbols(faces);
                        LazyHolder.add(b,type,"unity$items",caps,caps,false);
                    }));
            var bytes = cf.transformClass(model, patch);
            if (hits[0] != 1)
                throw new IOException("BlockEntity.setRemoved callback anchor");
            return bytes;
        });
    }
}
