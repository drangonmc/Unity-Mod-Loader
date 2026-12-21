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
    private static final ClassDesc BLOCK_POS=ClassDesc.of("net.minecraft.core.BlockPos");
    private static final ClassDesc LEVEL=ClassDesc.of("net.minecraft.world.level.Level");
    private static final ClassDesc STATE=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
    private static final ClassDesc DIR=ClassDesc.of("net.minecraft.core.Direction");
    private static final ClassDesc HOPPER=ClassDesc.of("net.minecraft.world.level.block.entity.Hopper");
    private static final ClassDesc BE=ClassDesc.of("net.minecraft.world.level.block.entity.HopperBlockEntity");
    private static final ClassDesc PAIR=ClassDesc.of("net.neoforged.neoforge.transfer.item.ContainerOrHandler");
    private static final ClassDesc CONTAINER=ClassDesc.of("net.minecraft.world.Container");
    private static final ClassDesc CORE=ClassDesc.of("mc.unity.core.HopperTransfers");
    private static final MethodTypeDesc AT=MethodTypeDesc.of(PAIR,LEVEL,BLOCK_POS,DIR);
    private static final MethodTypeDesc PRECISE=MethodTypeDesc.of(PAIR,LEVEL,BLOCK_POS,STATE,CD_double,CD_double,CD_double,DIR);
    private static final MethodTypeDesc ABOVE=MethodTypeDesc.of(PAIR,LEVEL,HOPPER,BLOCK_POS,STATE);

    // The two lookup calls must be visible to the platform's normal Mixin pipeline.
    static void endpoints(TransformPlan plan) {
        plan.add("net/minecraft/world/level/block/entity/HopperBlockEntity",TransformPlan.Stage.EXTENSIONS,28,
            "Container capability lookup","container or handler", (cf,model)->{
                int[] hits={0,0};
                var result=cf.transformClass(model,(out,element)->{
                    if(element instanceof Interfaces f){
                        var faces=new ArrayList<ClassDesc>();f.interfaces().forEach(i->faces.add(i.asSymbol()));
                        faces.add(ClassDesc.of("mc.unity.core.HopperTransfers$Clock"));out.withInterfaceSymbols(faces);
                    }else if(element instanceof MethodModel m && (m.methodName().equalsString("ejectItems") || m.methodName().equalsString("suckInItems"))){
                        boolean push=m.methodName().equalsString("ejectItems");
                        var ops=m.code().orElseThrow().elementStream().filter(Instruction.class::isInstance).map(Instruction.class::cast).toList();
                        String lookup=push?"getAttachedContainer":"getSourceContainer";
                        int at=java.util.stream.IntStream.range(0,ops.size()).filter(i->ops.get(i) instanceof InvokeInstruction call &&
                            call.owner().asSymbol().equals(BE) && call.name().equalsString(lookup)).findFirst().orElseThrow();
                        if(!(ops.get(at+1) instanceof StoreInstruction vanilla) || vanilla.typeKind()!=TypeKind.REFERENCE)
                            throw new IllegalStateException("Missing vanilla container assignment");
                        Label[] completed={null};
                        out.transformMethod(m,MethodTransform.transformingCode((c,ins)->{
                            if(completed[0]!=null && ins instanceof StoreInstruction store && store.slot()==vanilla.slot()){
                                c.with(ins).labelBinding(completed[0]);completed[0]=null;return;
                            }
                            if(!(ins instanceof InvokeInstruction call) || !call.owner().asSymbol().equals(BE) ||
                                    !call.name().equalsString(push?"getAttachedContainer":"getSourceContainer")){
                                c.with(ins);return;
                            }
                            hits[push?0:1]++;
                            int sourcePos=-1,sourceState=-1;
                            if(!push){
                                sourcePos=c.allocateLocal(TypeKind.REFERENCE);
                                sourceState=c.allocateLocal(TypeKind.REFERENCE);
                                c.dup2().astore(sourceState).astore(sourcePos);
                            }
                            if(push){
                                // level, pos, hopper -> level, pos.relative(facing), opposite
                                int direction=c.allocateLocal(TypeKind.REFERENCE);
                                c.getfield(BE,"facing",DIR).dup().astore(direction)
                                    .invokevirtual(BLOCK_POS,"relative",MethodTypeDesc.of(BLOCK_POS,DIR))
                                    .aload(direction).invokevirtual(DIR,"getOpposite",MethodTypeDesc.of(DIR))
                                    .invokestatic(BE,"getContainerOrHandlerAt",AT);
                            }else c.invokestatic(BE,"getSourceContainerOrHandler",ABOVE);
                            c.dup().aload(0).aload(1);
                            if(push)c.aload(2);
                            var ordinary=c.newLabel();
                            c.invokestatic(CORE,push?"pushEndpoint":"pullEndpoint",push?
                                MethodTypeDesc.of(CD_int,PAIR,LEVEL,BLOCK_POS,BE):MethodTypeDesc.of(CD_int,PAIR,LEVEL,HOPPER))
                                .dup().iflt(ordinary).swap().pop().ireturn().labelBinding(ordinary).pop()
                                .invokevirtual(PAIR,"container",MethodTypeDesc.of(CONTAINER));
                            // A missing platform endpoint still needs the vanilla lookup: other platforms
                            // can attach non-container storage at this INVOKE_ASSIGN site.
                            // Keep vanilla invocation, ASTORE and scope start contiguous for
                            // INVOKE_ASSIGN and named local capture. Never query an entity twice.
                            var absent=c.newLabel();
                            completed[0]=c.newLabel();
                            c.dup().ifnull(absent).astore(vanilla.slot()).goto_(completed[0])
                                .labelBinding(absent).pop().aload(0).aload(1);
                            if(push)c.aload(2);else c.aload(sourcePos).aload(sourceState);
                            c.with(call);
                        }));
                    }else out.with(element);
                });
                if(hits[0]!=1||hits[1]!=1)throw new IOException("Unexpected hopper transfer calls");
                return cf.transformClass(cf.parse(result),ClassTransform.endHandler(out->{
                    int pub=ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC,priv=ClassFile.ACC_PRIVATE|ClassFile.ACC_STATIC;
                    out.withMethodBody("getContainerOrHandlerAt",AT,pub,c->{
                        c.aload(0).aload(1).aload(0).aload(1).invokevirtual(LEVEL,"getBlockState",MethodTypeDesc.of(STATE,BLOCK_POS));
                        for(String axis:java.util.List.of("getX","getY","getZ"))
                            c.aload(1).invokevirtual(BLOCK_POS,axis,MethodTypeDesc.of(CD_int)).i2d().loadConstant(0.5d).dadd();
                        c.aload(2).invokestatic(BE,"getContainerOrHandlerAt",PRECISE).areturn();
                    });
                    out.withMethodBody("getContainerOrHandlerAt",PRECISE,priv,c->
                        c.aload(0).aload(1).aload(2).invokestatic(BE,"getBlockContainer",MethodTypeDesc.of(CONTAINER,LEVEL,BLOCK_POS,STATE))
                            .aload(0).aload(1).aload(2).dload(3).dload(5).dload(7).aload(9)
                            .invokestatic(CORE,"resolve",PRECISE.insertParameterTypes(0,CONTAINER)).areturn());
                    out.withMethodBody("getSourceContainerOrHandler",ABOVE,priv,c->
                        c.aload(0).aload(2).aload(3).aload(1).invokeinterface(HOPPER,"getLevelX",MethodTypeDesc.of(CD_double))
                            .aload(1).invokeinterface(HOPPER,"getLevelY",MethodTypeDesc.of(CD_double)).dconst_1().dadd()
                            .aload(1).invokeinterface(HOPPER,"getLevelZ",MethodTypeDesc.of(CD_double)).getstatic(DIR,"DOWN",DIR)
                            .invokestatic(BE,"getContainerOrHandlerAt",PRECISE).areturn());
                    out.withMethodBody("unityCooldown",MethodTypeDesc.of(CD_void,CD_int),ClassFile.ACC_PUBLIC,c->c.aload(0).iload(1).invokevirtual(BE,"setCooldown",MethodTypeDesc.of(CD_void,CD_int)).return_());
                    out.withMethodBody("unityCustomCooldown",MethodTypeDesc.of(CD_boolean),ClassFile.ACC_PUBLIC,c->c.aload(0).invokevirtual(BE,"isOnCustomCooldown",MethodTypeDesc.of(CD_boolean)).ireturn());
                    for(String name:java.util.List.of("unityTransferTick","getLastUpdateTime"))
                        out.withMethodBody(name,MethodTypeDesc.of(CD_long),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(BE,"tickedGameTime",CD_long).lreturn());
                }));
            });
    }
}
