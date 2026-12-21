package mc.unity.bootstrap;

import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeBuilder;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeTransform;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.Arrays;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
import static java.lang.constant.ConstantDescs.CD_boolean;

/** Keep outline callbacks in the extracted frame that owns them. */
final class OutlineStatePatches {
    private static final String STATE="net/minecraft/client/renderer/state/level/BlockOutlineRenderState";
    private static final String LIST="Ljava/util/List;";
    private static final String SIGNATURE="Ljava/util/List<Lnet/neoforged/neoforge/client/CustomBlockOutlineRenderer;>;";
    private static final String FIELD="customRenderers";

    static void add(TransformPlan plan){
        plan.addBytes(STATE,TransformPlan.Stage.PLUGIN_API, 5,"NeoForge client","outline record components",(cf,bytes)->{
            var reader=new ClassReader(bytes);
            var model=new ClassNode();reader.accept(model,0);
            var components=model.recordComponents;
            if(components.size()!=7)throw new IllegalStateException("Changed outline state record");
            Type[] types=components.stream().map(c->Type.getType(c.descriptor)).toArray(Type[]::new);
            String canonical=Type.getMethodDescriptor(Type.VOID_TYPE,types);
            model.interfaces.add("mc/unity/client/MachineModels$Outline");
            model.fields.add(new FieldNode(ACC_PRIVATE|ACC_FINAL,FIELD,LIST,SIGNATURE,null));
            components.add(new RecordComponentNode(FIELD,LIST,SIGNATURE));
            int constructors=0,objectMethods=0;
            for(var method:model.methods){
                if(method.name.equals("<init>") && method.desc.equals(canonical)){
                    for(var ins:method.instructions.toArray())if(ins.getOpcode()==RETURN){
                        var init=new InsnList();
                        init.add(new VarInsnNode(ALOAD,0));
                        init.add(new MethodInsnNode(INVOKESTATIC,"java/util/List","of","()"+LIST,true));
                        init.add(new FieldInsnNode(PUTFIELD,STATE,FIELD,LIST));
                        method.instructions.insertBefore(ins,init);constructors++;
                    }
                }
                for(var ins:method.instructions)if(ins instanceof InvokeDynamicInsnNode call && call.bsm.getOwner().equals("java/lang/runtime/ObjectMethods")){
                    call.bsmArgs=Arrays.copyOf(call.bsmArgs,call.bsmArgs.length+1);
                    call.bsmArgs[1]=call.bsmArgs[1]+";"+FIELD;
                    call.bsmArgs[call.bsmArgs.length-1]=new Handle(H_GETFIELD,STATE,FIELD,LIST,false);
                    objectMethods++;
                }
            }
            if(constructors!=1 || objectMethods!=3)throw new IllegalStateException("Changed outline record methods");
            var getter=new MethodNode(ACC_PUBLIC,FIELD,"()"+LIST,"()"+SIGNATURE,null);
            getter.visitVarInsn(ALOAD,0);getter.visitFieldInsn(GETFIELD,STATE,FIELD,LIST);getter.visitInsn(ARETURN);
            model.methods.add(getter);
            for(int baseLength:new int[]{4,7}){
                Type[] args=Arrays.copyOf(types,baseLength+1);args[baseLength]=Type.getType(LIST);
                var ctor=new MethodNode(ACC_PUBLIC,"<init>",Type.getMethodDescriptor(Type.VOID_TYPE,args),null,null);
                ctor.visitVarInsn(ALOAD,0);
                for(int i=0;i<baseLength;i++)ctor.visitVarInsn(types[i].getOpcode(ILOAD),i+1);
                for(int i=baseLength;i<7;i++)ctor.visitInsn(ACONST_NULL);
                ctor.visitMethodInsn(INVOKESPECIAL,STATE,"<init>",canonical,false);
                ctor.visitVarInsn(ALOAD,0);ctor.visitVarInsn(ALOAD,baseLength+1);
                ctor.visitFieldInsn(PUTFIELD,STATE,FIELD,LIST);ctor.visitInsn(RETURN);model.methods.add(ctor);
            }
            return TransformPlan.emit(cf,reader,model);
        });
        var hook=ClassDesc.of("mc.unity.client.MachineModels");
        var desc=MethodTypeDesc.of(CD_boolean,ClassDesc.of("com.mojang.blaze3d.vertex.PoseStack"),
            ClassDesc.of("net.minecraft.client.renderer.SubmitNodeCollector"),ClassDesc.of("net.minecraft.client.renderer.state.level.LevelRenderState"));
        plan.add("net/minecraft/client/renderer/LevelRenderer",TransformPlan.Stage.PLUGIN_API, 5,"NeoForge client","submit custom block outlines",(cf,model)->{
            int[] hits={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("submitBlockOutline") &&
                m.methodTypeSymbol().equals(desc.changeReturnType(java.lang.constant.ConstantDescs.CD_void)),new CodeTransform(){
                public void atStart(CodeBuilder b){var next=b.newLabel();b.aload(1).aload(2).aload(3).invokestatic(hook,"drawOutline",desc).ifeq(next).return_().labelBinding(next);hits[0]++;}
                public void accept(CodeBuilder b,CodeElement e){b.with(e);}
            }));
            if(hits[0]!=1)throw new IllegalStateException("Changed outline submission");return result;
        });
    }
}
