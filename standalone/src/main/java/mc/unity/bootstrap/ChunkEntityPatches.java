package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.Arrays;
import static java.lang.constant.ConstantDescs.*;

final class ChunkEntityPatches {
    static void add(TransformPlan plan){
        String name="net/minecraft/world/level/entity/PersistentEntitySectionManager";
        var owner=ClassDesc.ofInternalName(name);
        var reads=ClassDesc.of("mc.unity.runtime.ChunkEntityReads");var access=reads.nested("Access");
        var future=ClassDesc.of("java.util.concurrent.CompletableFuture");
        plan.add(name,TransformPlan.Stage.EXTENSIONS, 35,"Bukkit chunk entities","native load completion",(cf,model)->{
            int[] hits=new int[6];
            var methods=ClassTransform.transformingMethods(m->true,(method,element)->{
                if(!(element instanceof CodeModel code)){method.with(element);return;}
                String methodName=code.parent().orElseThrow().methodName().stringValue();
                if(!java.util.Set.of("<init>","requestChunkLoad","processPendingLoads").contains(methodName)){method.with(element);return;}
                method.transformCode(code,new CodeTransform(){
                    public void atStart(CodeBuilder b){
                        if(methodName.equals("processPendingLoads")){
                            hits[5]++;
                            b.aload(0).invokestatic(reads,"discardFailures",MethodTypeDesc.of(CD_void,access));
                        }
                    }
                    public void accept(CodeBuilder b,CodeElement e){
                    if(methodName.equals("<init>") && e instanceof ReturnInstruction){
                        hits[0]++;b.aload(0).new_(reads).dup().invokespecial(reads,"<init>",MethodTypeDesc.of(CD_void)).putfield(owner,"unityEntityReads",reads);
                    }
                    if(methodName.equals("processPendingLoads") && e instanceof InvokeInstruction call){
                        if(call.owner().asInternalName().equals("net/minecraft/world/level/entity/ChunkEntities") && call.name().equalsString("getEntities") && call.type().equalsString("()Ljava/util/stream/Stream;")){
                            hits[3]++;return; // Keep the containing record on the operand stack for the callback scope.
                        }
                        if(call.owner().asInternalName().equals("java/util/stream/Stream") && call.name().equalsString("forEach") && call.type().equalsString("(Ljava/util/function/Consumer;)V")){
                            hits[4]++;b.aload(0).invokestatic(reads,"apply",MethodTypeDesc.of(CD_void,ClassDesc.of("net.minecraft.world.level.entity.ChunkEntities"),ClassDesc.of("java.util.function.Consumer"),access));return;
                        }
                    }
                    b.with(e);
                    if(e instanceof InvokeInstruction call){
                        if(methodName.equals("requestChunkLoad") && call.owner().asSymbol().equals(future) && call.name().equalsString("thenAccept")){
                            hits[1]++;b.aload(0).lload(1).invokestatic(reads,"started",MethodTypeDesc.of(future,future,access,CD_long));
                        }
                        if(methodName.equals("processPendingLoads") && call.owner().asInternalName().equals("net/minecraft/world/level/ChunkPos") &&
                                call.type().equalsString("()J")){
                            hits[2]++;b.aload(0).invokestatic(reads,"finished",MethodTypeDesc.of(CD_long,CD_long,access));
                        }
                    }
                    }
                });
            });
            var result=cf.transformClass(model,methods.andThen(ClassTransform.endHandler(b->{
                var interfaces=new java.util.ArrayList<ClassDesc>();
                model.interfaces().forEach(c->interfaces.add(c.asSymbol()));interfaces.add(access);
                b.with(Interfaces.ofSymbols(interfaces));
                b.withField("unityEntityReads",reads,ClassFile.ACC_PRIVATE|ClassFile.ACC_FINAL);
                b.withMethodBody("unityEntityReads",MethodTypeDesc.of(reads),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(owner,"unityEntityReads",reads).areturn());
            })));
            if(!Arrays.equals(hits,new int[]{1,1,1,1,1,1}))throw new IOException("Changed chunk entity read anchors "+Arrays.toString(hits));
            return result;
        });
    }
}
