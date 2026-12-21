package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

final class NeighborPatches {
    private static final String BASE="net/minecraft/world/level/", RED=BASE+"redstone/";
    private static final ClassDesc LEVEL=ClassDesc.ofInternalName(BASE+"Level"),POS=ClassDesc.of("net.minecraft.core.BlockPos"),
        BLOCK=ClassDesc.ofInternalName(BASE+"block/Block"), DIR=ClassDesc.of("net.minecraft.core.Direction"), ORDER=DIR.arrayType(),
        ORIENT=ClassDesc.ofInternalName(RED+"Orientation"),QUEUE=ClassDesc.ofInternalName(RED+"CollectingNeighborUpdater"),
        TASK=QUEUE.nested("MultiNeighborUpdate"),ENTRY=QUEUE.nested("NeighborUpdates"),
        API=ClassDesc.of("net.neoforged.neoforge.event.EventHooks");
    private static final MethodTypeDesc NATIVE=MethodTypeDesc.of(ConstantDescs.CD_void,POS,BLOCK,DIR,ORIENT);
    private static final MethodTypeDesc SELECTED=NATIVE.insertParameterTypes(NATIVE.parameterCount(),ORDER);
    static void add(TransformPlan plan){
        // The native queue owns recursion order, orientation, update limits and exception handling.
        plan.add(RED+"CollectingNeighborUpdater$MultiNeighborUpdate",TransformPlan.Stage.EXTENSIONS, 25,"Unity neighbors","task iteration order",(cf,m)->{
            int[] hits={0,0};
            byte[] first=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(builder,e)->{
                if(!(e instanceof CodeModel body)){builder.with(e);return;}
                String name=body.parent().orElseThrow().methodName().stringValue();
                builder.transformCode(body,(b,element)->{
                    if(name.equals("<init>") && element instanceof ReturnInstruction){
                        hits[0]++;b.aload(0).getstatic(ClassDesc.ofInternalName(RED+"NeighborUpdater"),"UPDATE_ORDER",ORDER).putfield(TASK,"unityOrder",ORDER);
                    }
                    if((name.equals("runNext") || name.equals("forEachUpdatedPos")) && element instanceof FieldInstruction f && f.opcode()==Opcode.GETSTATIC && f.name().equalsString("UPDATE_ORDER")){
                        hits[1]++;b.aload(0).getfield(TASK,"unityOrder",ORDER);
                    }else b.with(element);
                });
            }));
            if(hits[0]!=1 || hits[1]<2)throw new IOException("Changed native neighbor iteration "+Arrays.toString(hits));
            return cf.transformClass(cf.parse(first),ClassTransform.endHandler(b->b.withField("unityOrder",ORDER,ClassFile.ACC_PRIVATE)));
        });
        plan.add(RED+"CollectingNeighborUpdater",TransformPlan.Stage.EXTENSIONS, 25,"Unity neighbors","enqueue filtered task",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(builder->
            builder.withMethodBody("unityNotify",SELECTED,ClassFile.ACC_PUBLIC,b->{
                var partial=b.newLabel();b.aload(5).ifnonnull(partial)
                    .aload(0).aload(1).aload(2).aload(3).aload(4).invokevirtual(QUEUE,"updateNeighborsAtExceptFromFacing",NATIVE).return_()
                    .labelBinding(partial).aload(0).aload(1).new_(TASK).dup().aload(1).invokevirtual(POS,"immutable",MethodTypeDesc.of(POS))
                    .aload(2).aload(4).aload(3).invokespecial(TASK,"<init>",MethodTypeDesc.of(ConstantDescs.CD_void,POS,BLOCK,ORIENT,DIR))
                    .dup().iconst_0().putfield(TASK,"idx",ConstantDescs.CD_int).dup().aload(5).putfield(TASK,"unityOrder",ORDER).invokevirtual(QUEUE,"addAndRun",MethodTypeDesc.of(ConstantDescs.CD_void,POS,ENTRY)).return_();
            }))));
        for(var owner:List.of(BASE+"Level","net/minecraft/server/level/ServerLevel")){
            boolean server=owner.endsWith("/ServerLevel");
            plan.add(owner,TransformPlan.Stage.EXTENSIONS, 25,"NeoForge neighbors","cancel or filter propagation",(cf,m)->{
                int[] entries={0,0},calls={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(builder,e)->{
                    if(!(e instanceof CodeModel body)){builder.with(e);return;}
                    var md=body.parent().orElseThrow();boolean except=md.methodName().equalsString("updateNeighborsAtExceptFromFacing") && md.methodTypeSymbol().equals(NATIVE);
                    if(!except && !(md.methodName().equalsString("updateNeighborsAt") && md.methodTypeSymbol().equals(MethodTypeDesc.of(ConstantDescs.CD_void,POS,BLOCK,ORIENT)))){builder.with(e);return;}
                    builder.transformCode(body,new CodeTransform(){
                        int order;
                        public void atStart(CodeBuilder b){
                            entries[except?1:0]++;order=b.allocateLocal(TypeKind.REFERENCE);
                            var go=b.newLabel();b.aload(0).aload(1);
                            if(except)b.aload(3);else b.aconst_null();
                            b.invokestatic(API,"neighborOrder",MethodTypeDesc.of(ORDER,LEVEL,POS,DIR)).astore(order)
                                .aload(order).ifnull(go).aload(order).arraylength().ifne(go).return_().labelBinding(go);
                        }
                        public void accept(CodeBuilder b,CodeElement el){
                            if(server && el instanceof InvokeInstruction i && i.owner().asSymbol().equals(QUEUE)
                                    && i.name().equalsString("updateNeighborsAtExceptFromFacing") && i.typeSymbol().equals(NATIVE)){
                                calls[0]++;b.aload(order).invokevirtual(QUEUE,"unityNotify",SELECTED);
                            }else b.with(el);
                        }
                    });
                }));
                if(!Arrays.equals(entries,new int[]{1,1})||calls[0]!=(server?2:0))throw new IOException("Changed neighbor update anchors "+owner);
                return bytes;
            });
        }
    }
}

