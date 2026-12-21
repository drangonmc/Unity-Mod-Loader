package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.ArrayList;
import static java.lang.constant.ConstantDescs.*;

final class HopperPatches {
    static void slots(TransformPlan plan){
        String name="net/minecraft/world/inventory/Slot";var slot=ClassDesc.ofInternalName(name);
        var id=ClassDesc.of("net.minecraft.resources.Identifier");var inv=ClassDesc.of("net.minecraft.world.Container");
        plan.add(name,TransformPlan.Stage.WORLD, 20,"Transfer menus","inventory index and background",(cf,model)->{
            int[] hits={0};
            byte[] bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("getNoItemIcon") &&
                    m.methodTypeSymbol().equals(MethodTypeDesc.of(id)),(code,element)->{
                if(element instanceof Instruction instruction && instruction.opcode()==Opcode.ACONST_NULL){
                    code.aload(0).getfield(slot,"unity$slotBackground",id);hits[0]++;
                }else code.with(element);
            }).andThen(ClassTransform.endHandler(out->{
                out.withField("unity$slotBackground",id,ClassFile.ACC_PRIVATE);
                out.withMethodBody("getSlotIndex",MethodTypeDesc.of(CD_int),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(slot,"slot",CD_int).ireturn());
                out.withMethodBody("isSameInventory",MethodTypeDesc.of(CD_boolean,slot),ClassFile.ACC_PUBLIC,c->{
                    var other=c.newLabel();c.aload(0).getfield(slot,"container",inv).aload(1).getfield(slot,"container",inv)
                        .if_acmpne(other).iconst_1().ireturn().labelBinding(other).iconst_0().ireturn();
                });
                out.withMethodBody("setBackground",MethodTypeDesc.of(slot,id),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1)
                    .putfield(slot,"unity$slotBackground",id).aload(0).areturn());
            })));
            if(hits[0]!=1)throw new IOException("Changed vanilla Slot.getNoItemIcon");
            return bytes;
        });
    }
    static byte[] apply(ClassLoader loader,byte[] input) throws IOException {
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(loader).cached()));
        var model=cf.parse(input);
        String path="net/minecraft/world/level/block/entity/HopperBlockEntity";
        var type=ClassDesc.ofInternalName(path);
        var core=ClassDesc.of("mc.unity.core.HopperTransfers");

            int[] counts={0,0};
            var bytes=cf.transformClass(model,((ClassTransform)(out,element)->{
                if(element instanceof Interfaces f){
                    var faces=new ArrayList<ClassDesc>();f.interfaces().forEach(i->faces.add(i.asSymbol()));
                    faces.add(ClassDesc.of("mc.unity.core.HopperTransfers$Clock"));out.withInterfaceSymbols(faces);
                }else if(element instanceof MethodModel m && (m.methodName().equalsString("ejectItems") || m.methodName().equalsString("suckInItems"))){
                    boolean push=m.methodName().equalsString("ejectItems");
                    out.transformMethod(m,MethodTransform.transformingCode((c,ins)->{
                        c.with(ins);
                        if(ins instanceof InvokeInstruction call && call.name().equalsString(push?"getAttachedContainer":"getSourceContainer")){
                            counts[push?0:1]++;
                            c.dup().aload(0).aload(1);
                            if(push)c.aload(2);
                            var original=c.newLabel();
                            c.invokestatic(core,push?"push":"pull",MethodTypeDesc.ofDescriptor(
                                "(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;"+(push?"Lnet/minecraft/core/BlockPos;":"")+"Lnet/minecraft/world/level/block/entity/"+
                                (push?"HopperBlockEntity":"Hopper")+";)I")).dup().iflt(original).swap().pop().ireturn().labelBinding(original).pop();
                        }
                    }));
                }else out.with(element);
            }).andThen(ClassTransform.endHandler(out->{
                out.withMethodBody("unityCooldown",MethodTypeDesc.of(CD_void,CD_int),ClassFile.ACC_PUBLIC,c->c.aload(0).iload(1).invokevirtual(type,"setCooldown",MethodTypeDesc.of(CD_void,CD_int)).return_());
                out.withMethodBody("unityCustomCooldown",MethodTypeDesc.of(CD_boolean),ClassFile.ACC_PUBLIC,c->c.aload(0).invokevirtual(type,"isOnCustomCooldown",MethodTypeDesc.of(CD_boolean)).ireturn());
                out.withMethodBody("unityTransferTick",MethodTypeDesc.of(CD_long),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(type,"tickedGameTime",CD_long).lreturn());
            })));
            if(counts[0]!=1 || counts[1]!=1)throw new IOException("Minecraft 26.2 hopper lookup anchors changed");
            return bytes;
    }
}
