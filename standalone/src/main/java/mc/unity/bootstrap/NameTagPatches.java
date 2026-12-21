package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.Arrays;

final class NameTagPatches {
    static void add(TransformPlan plan){
        var target="net/minecraft/client/renderer/entity/EntityRenderer";
        var renderer=ClassDesc.ofInternalName(target);
        var entity=ClassDesc.of("net.minecraft.world.entity.Entity");
        var state=ClassDesc.of("net.minecraft.client.renderer.entity.state.EntityRenderState");
        var hook=ClassDesc.of("mc.unity.client.NeoNameTags");
        var event=ClassDesc.of("net.neoforged.neoforge.client.event.RenderNameTagEvent$CanRender");
        var text=ClassDesc.of("net.minecraft.network.chat.Component");
        plan.add(target,TransformPlan.Stage.EXTENSIONS, 33,"NeoForge name visibility","extractNameTags",(cf,m)->{
            int[] hits=new int[3];
            var result=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("extractNameTags") && md.methodTypeSymbol().parameterCount()==5,
                CodeTransform.ofStateful(()->new CodeTransform(){
                    int slot;boolean predicate;
                    public void atStart(CodeBuilder b){slot=b.allocateLocal(TypeKind.REFERENCE);b.aconst_null().astore(slot);}
                    public void accept(CodeBuilder b,CodeElement x){
                        if(x instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD && f.name().equalsString("distanceToCameraSq")){
                            hits[0]++;b.with(x).aload(0).aload(1).aload(2).fload(3).invokestatic(hook,"query",MethodTypeDesc.of(event,renderer,entity,state,ConstantDescs.CD_float)).astore(slot);
                            predicate=true;return;
                        }
                        if(predicate){
                            if(x instanceof StoreInstruction st && st.typeKind()==TypeKind.INT){
                                predicate=false;hits[1]++;b.aload(slot).aload(0).aload(1).aload(2).dload(4)
                                    .invokestatic(hook,"visible",MethodTypeDesc.of(ConstantDescs.CD_boolean,event,renderer,entity,state,ConstantDescs.CD_double)).with(x);
                            }else if(x instanceof InvokeInstruction i && !(i.name().equalsString("square")||i.name().equalsString("shouldShowName")))throw new IllegalStateException("Unknown name visibility predicate "+i.name());
                            return;
                        }
                        if(x instanceof InvokeInstruction i && i.name().equalsString("getNameTag")){
                            hits[2]++;b.aload(slot).invokestatic(hook,"text",MethodTypeDesc.of(text,renderer,entity,event));return;
                        }
                        b.with(x);
                    }
                })));
            if(!Arrays.equals(hits,new int[]{1,1,1}))throw new IOException("Changed name visibility method "+Arrays.toString(hits));
            return result;
        });
    }
}
