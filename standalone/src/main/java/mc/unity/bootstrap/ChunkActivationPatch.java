/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.Arrays;
import static java.lang.constant.ConstantDescs.*;

/** A synchronous query from a post-load or capability callback must never join its own future. */
final class ChunkActivationPatch {
    private static final ClassDesc HOLDER=ClassDesc.of("net.minecraft.server.level.GenerationChunkHolder");
    private static final ClassDesc VISIBLE=ClassDesc.of("net.minecraft.server.level.ChunkHolder");
    private static final ClassDesc CHUNK=ClassDesc.of("net.minecraft.world.level.chunk.LevelChunk");
    private static final ClassDesc CACHE=ClassDesc.of("net.minecraft.server.level.ServerChunkCache");
    private static final String ACTIVE="currentlyLoading";
    static void add(TransformPlan plan){
        plan.add("net/minecraft/server/level/GenerationChunkHolder",TransformPlan.Stage.EXTENSIONS,23,
            "Chunk activation",ACTIVE,(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->
                c.withField(ACTIVE,CHUNK,ClassFile.ACC_PUBLIC|ClassFile.ACC_VOLATILE))));
        plan.add("net/minecraft/world/level/chunk/status/ChunkStatusTasks",TransformPlan.Stage.EXTENSIONS,23,
            "Chunk activation","post-load scopes",(cf,model)->{
                int[] hits={0,0,0};
                byte[] result=cf.transformClass(model,ClassTransform.transformingMethods(
                    md->md.methodTypeSymbol().parameterList().contains(HOLDER) && md.flags().has(java.lang.reflect.AccessFlag.STATIC),
                    (method,e)->{
                        if(!(e instanceof CodeModel body)){method.with(e);return;}
                        if(!body.elementStream().anyMatch(x->x instanceof InvokeInstruction i && i.owner().asSymbol().equals(CHUNK)
                             && i.name().equalsString("runPostLoad"))){method.with(e);return;}
                        int index=body.parent().orElseThrow().methodTypeSymbol().parameterList().indexOf(HOLDER);
                        method.transformCode(body,new CodeTransform(){
                            final Label[] begin=new Label[2],end=new Label[2],fail=new Label[2];
                            int holder;
                            @Override public void atStart(CodeBuilder c){
                                holder=c.parameterSlot(index);
                                for(int i=0;i<2;i++){
                                    begin[i]=c.newLabel();end[i]=c.newLabel();fail[i]=c.newLabel();
                                    c.exceptionCatchAll(begin[i],end[i],fail[i]);
                                }
                            }
                            private void close(CodeBuilder c,int index){
                                var done=c.newLabel();
                                c.labelBinding(end[index]).aload(holder).aconst_null().putfield(HOLDER,ACTIVE,CHUNK)
                                    .goto_(done).labelBinding(fail[index]).aload(holder).aconst_null().putfield(HOLDER,ACTIVE,CHUNK)
                                    .athrow().labelBinding(done);
                            }
                            public void accept(CodeBuilder c,CodeElement e){
                                if(e instanceof InvokeInstruction i && i.owner().asSymbol().equals(CHUNK)){
                                    int part=i.name().equalsString("runPostLoad")?0:i.name().equalsString("registerAllBlockEntitiesAfterLevelLoad")?1:-1;
                                    if(part>=0){
                                        hits[part]++;
                                        c.dup().aload(holder).swap().putfield(HOLDER,ACTIVE,CHUNK).labelBinding(begin[part]).with(i);
                                        if(part==0)close(c,part);
                                        return;
                                    }
                                    if(i.name().equalsString("setUnsavedListener")){
                                        hits[2]++;c.with(i);close(c,1);return;
                                    }
                                }
                                c.with(e);
                            }
                        });
                    }));
                if(!Arrays.equals(hits,new int[]{1,1,1}))throw new IOException("Changed activation boundaries "+Arrays.toString(hits));
                return result;
            });
        plan.add("net/minecraft/server/level/ServerChunkCache",TransformPlan.Stage.EXTENSIONS,23,"Chunk activation",
            "sync lookups",(cf,model)->{
                int[] hits={0};
                // pack is reached on the main thread only. Preserve all cross-thread forwarding.
                var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                    md->md.methodName().equalsString("getChunk") || md.methodName().equalsString("getChunkNow"),(c,e)->{
                        c.with(e);
                        if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/minecraft/world/level/ChunkPos")
                            && call.name().equalsString("pack") && call.type().equalsString("(II)J")){
                            hits[0]++;
                            var empty=c.newLabel();
                            c.aload(0).iload(1).iload(2).with(call)
                                .invokevirtual(CACHE,"getVisibleChunkIfPresent",MethodTypeDesc.of(VISIBLE,CD_long))
                                .dup().ifnull(empty).getfield(HOLDER,ACTIVE,CHUNK).dup().ifnull(empty)
                                .dup_x2().pop().pop2().areturn().labelBinding(empty).pop();
                        }
                    }));
                if(hits[0]!=2)throw new IOException("Changed synchronous chunk queries "+hits[0]);
                return result;
            });
    }
}