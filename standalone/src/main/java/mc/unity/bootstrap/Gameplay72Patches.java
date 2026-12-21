package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

/** The turn of the operation is identified by owner, method and descriptor, never a compiler local. */
final class Gameplay72Patches {
    static final ClassDesc HOOK=ClassDesc.of("mc.unity.adapter.common.PlaySignals");
    static final String PLAYER="net/minecraft/world/entity/player/Player", SP="net/minecraft/server/level/ServerPlayer",
        SERVER="net/minecraft/server/level/ServerLevel", LIST="net/minecraft/server/players/PlayerList",
        ENTITY="net/minecraft/world/entity/Entity", LIVING="net/minecraft/world/entity/LivingEntity",
        ITEM="net/minecraft/world/item/ItemStack", ADV="net/minecraft/server/PlayerAdvancements",
        AH="net/minecraft/advancements/AdvancementHolder", CHAT="net/minecraft/network/chat/",
        MOB="net/minecraft/world/entity/Mob";
    static MethodTypeDesc mt(String desc){return MethodTypeDesc.ofDescriptor(desc);}
    static ClassDesc type(String name){return ClassDesc.ofInternalName(name);}
    static String ref(String name){return "L"+name+";";}
    interface Write { void apply(CodeBuilder code); }
    static void entry(TransformPlan plan,String owner,String name,String desc,Write action){
        plan.add(owner,TransformPlan.Stage.GAMEPLAY,19,"Shared gameplay",name+desc,(cf,m)->{
            int[] hit={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString(name)&&method.methodType().equalsString(desc),
                new CodeTransform(){
                    public void atStart(CodeBuilder code){hit[0]++;action.apply(code);}
                    public void accept(CodeBuilder code,CodeElement e){code.with(e);}
                }));
            if(hit[0]!=1)throw new IOException(owner+"."+name+" expected one entry, found "+hit[0]);
            return bytes;
        });
    }
    static void call(TransformPlan plan,String owner,String method,String target,String name,int expected,
                     java.util.function.BiConsumer<CodeBuilder,InvokeInstruction> action){
        plan.add(owner,TransformPlan.Stage.GAMEPLAY,19,"Shared gameplay",method+" -> "+target+"."+name,(cf,m)->{
            int[] hits={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                md->md.methodName().equalsString(method),(code,e)->{
                    if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(target) && i.name().equalsString(name)){
                        hits[0]++;action.accept(code,i);
                    }else code.with(e);
                }));
            if(hits[0]!=expected)throw new IOException(owner+"."+method+" -> "+name+" found "+hits[0]);
            return bytes;
        });
    }
    static void add(TransformPlan plan){
        String arguments="net/minecraft/commands/synchronization/ArgumentTypeInfos";
        plan.add(arguments,TransformPlan.Stage.PLATFORM_ABI,7,"Command arguments","registerByClass",(cf,m)->{
            var map=ClassDesc.of("java.util.Map");
            var info=ClassDesc.of("net.minecraft.commands.synchronization.ArgumentTypeInfo");
            if(m.fields().stream().filter(f->f.fieldName().equalsString("BY_CLASS") && f.fieldTypeSymbol().equals(map)).count()!=1)
                throw new IOException("Changed command argument index");
            return cf.transformClass(m,ClassTransform.endHandler(c->c.withMethodBody("registerByClass",
                MethodTypeDesc.of(info,CD_Class,info),ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC|ClassFile.ACC_SYNCHRONIZED,
                code->code.getstatic(type(arguments),"BY_CLASS",map).aload(0).aload(1)
                    .invokeinterface(map,"put",MethodTypeDesc.of(CD_Object,CD_Object,CD_Object)).pop().aload(1).areturn())));
        });
        entry(plan,LIVING,"heal","(F)V",c->{
            var proceed=c.newLabel();
            c.aload(0).fload(1).invokestatic(HOOK,"heal",mt("("+ref(LIVING)+"F)F"))
                .fstore(1).fload(1).fconst_0().fcmpl().ifgt(proceed).return_().labelBinding(proceed);
        });
        entry(plan,SP,"triggerDimensionChangeTriggers","("+ref(SERVER)+")V",
            c->c.aload(0).aload(1).invokestatic(HOOK,"dimension",mt("("+ref(SP)+ref(SERVER)+")V")));
        plan.add(ENTITY,TransformPlan.Stage.GAMEPLAY,19,"Shared gameplay","teleportCrossDimension result",(cf,m)->{
            int[] hits={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                md->md.methodName().equalsString("teleportCrossDimension"),(c,e)->{
                    if(e instanceof ReturnInstruction r && r.opcode()==Opcode.ARETURN){
                        hits[0]++;c.dup().aload(0).aload(1).aload(2).invokestatic(HOOK,"moved",
                            mt("("+ref(ENTITY)+ref(ENTITY)+ref(SERVER)+ref(SERVER)+")V"));
                    }
                    c.with(e);
                }));
            if(hits[0]!=2)throw new IOException("Changed cross-dimension returns "+hits[0]);
            return bytes;
        });
        plan.add("net/minecraft/world/level/block/piston/PistonBaseBlock",TransformPlan.Stage.GAMEPLAY,19,
                "Shared gameplay","accepted piston movement",(cf,m)->{
            int[] hits={0,0};
            var signature=mt("(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;IZ)Z");
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("triggerEvent"),(c,e)->{
                    if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/minecraft/world/level/Level") &&
                        call.name().equalsString("getRandom")){
                        hits[0]++;
                        // Vanilla has already checked that the scheduled signal is still valid.
                        var proceed=c.newLabel();
                        c.aload(2).aload(3).aload(1).iload(4).iconst_0().invokestatic(HOOK,"piston",signature)
                            .ifeq(proceed).pop().iconst_0().ireturn().labelBinding(proceed);
                    }
                    if(e instanceof ReturnInstruction r && r.opcode()==Opcode.IRETURN){
                        hits[1]++;
                        var end=c.newLabel();
                        c.dup().ifeq(end).aload(2).aload(3).aload(1).iload(4).iconst_1()
                            .invokestatic(HOOK,"piston",signature).pop().labelBinding(end);
                    }
                    c.with(e);
                }));
            if(hits[0]!=1 || hits[1]!=4)throw new IOException("Changed piston checks "+java.util.Arrays.toString(hits));
            return bytes;
        });
        for(boolean furnace:new boolean[]{false,true}){
            String slot="net/minecraft/world/inventory/"+(furnace?"FurnaceResultSlot":"ResultSlot");
            call(plan,slot,"checkTakeAchievements",ITEM,"onCraftedBy",1,(c,i)->{
                c.with(i).aload(0).getfield(type(slot),"player",type(PLAYER)).aload(1).aload(0);
                if(furnace)c.getfield(type(slot),"removeCount",CD_int)
                    .invokestatic(HOOK,"smelted",mt("("+ref(PLAYER)+ref(ITEM)+"I)V"));
                else c.getfield(type(slot),"craftSlots",type("net/minecraft/world/inventory/CraftingContainer"))
                    .invokestatic(HOOK,"crafted",mt("("+ref(PLAYER)+ref(ITEM)+"Lnet/minecraft/world/Container;)V"));
            });
        }
        for(boolean grant:new boolean[]{false,true}){
            String progress="net/minecraft/advancements/AdvancementProgress";
            call(plan,ADV,grant?"award":"revoke",progress,grant?"grantProgress":"revokeProgress",1,(c,i)->
                c.aload(0).getfield(type(ADV),"player",type(SP)).aload(1).loadConstant(grant?1:0)
                    .invokestatic(HOOK,"progress",mt("("+ref(progress)+"Ljava/lang/String;"+ref(SP)+ref(AH)+"Z)Z")));
        }
        call(plan,ADV,"award","net/minecraft/advancements/AdvancementRewards","grant",1,(c,i)->
            c.with(i).aload(0).getfield(type(ADV),"player",type(SP)).aload(1).invokestatic(HOOK,"earned",mt("("+ref(SP)+ref(AH)+")V")));
        call(plan,LIVING,"die",ENTITY,"killedEntity",1,(c,i)->c.with(i).aload(0).aload(1)
            .invokestatic(HOOK,"killed",mt("("+ref(LIVING)+"Lnet/minecraft/world/damagesource/DamageSource;)V")));
        for(String name:java.util.List.of("isValidPositionForMob","spawnMobsForChunkGeneration")){
            String target="net/minecraft/world/level/NaturalSpawner";
            // Keep both INVOKEVIRTUAL sites for later Mixin redirects. Only an explicit
            // position result bypasses the two original checks. A default decision leaves
            // the original short-circuit, including third-party transformations, intact.
            plan.add(target,TransformPlan.Stage.GAMEPLAY,19,"Shared gameplay","position "+name,(cf,model)->{
                int[] hits=new int[2];
                var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                    method->method.methodName().equalsString(name),CodeTransform.ofStateful(()->new CodeTransform(){
                        int decision=-1;
                        @Override public void accept(CodeBuilder c,CodeElement element){
                            if(element instanceof InvokeInstruction call && call.owner().asInternalName().equals(MOB)){
                                if(call.name().equalsString("checkSpawnRules") && call.type().equalsString(
                                   "(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/entity/EntitySpawnReason;)Z")){
                                    hits[0]++;
                                    int reason=c.allocateLocal(TypeKind.REFERENCE),world=c.allocateLocal(TypeKind.REFERENCE),
                                        mob=c.allocateLocal(TypeKind.REFERENCE);
                                    decision=c.allocateLocal(TypeKind.INT);
                                    var ordinary=c.newLabel();var done=c.newLabel();
                                    c.astore(reason).astore(world).astore(mob).aload(mob).aload(world).aload(reason)
                                        .invokestatic(HOOK,"spawnPosition",call.typeSymbol().insertParameterTypes(0,type(MOB)).changeReturnType(CD_int))
                                        .istore(decision).iload(decision).ifeq(ordinary).iload(decision).iconst_0()
                                        .invokestatic(ClassDesc.of("java.lang.Math"),"max",mt("(II)I")).goto_(done)
                                        .labelBinding(ordinary).aload(mob).aload(world).aload(reason).with(call).labelBinding(done);
                                    return;
                                }
                                if(call.name().equalsString("checkSpawnObstruction") && call.type().equalsString("(Lnet/minecraft/world/level/LevelReader;)Z")){
                                    hits[1]++;
                                    if(decision<0)throw new IllegalStateException("Obstruction before spawn position");
                                    var ordinary=c.newLabel();var done=c.newLabel();
                                    c.iload(decision).ifeq(ordinary).pop2().iconst_1().goto_(done)
                                        .labelBinding(ordinary).with(call).labelBinding(done);
                                    return;
                                }
                            }
                            c.with(element);
                        }
                    })));
                if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed paired spawn checks "+name);
                return bytes;
            });
        }
        for(boolean player:new boolean[]{false,true}){
            String args="("+ref(CHAT+"PlayerChatMessage")+ref(player?SP:"net/minecraft/commands/CommandSourceStack")+ref(CHAT+"ChatType$Bound")+")";
            entry(plan,LIST,"broadcastChatMessage",args+"V",c->{
                var go=c.newLabel();
                c.aload(1).aload(2).aload(3).invokestatic(HOOK,player?"playerMessage":"command",mt(args+"Z"))
                    .ifne(go).return_().labelBinding(go);
            });
        }
        entry(plan,LIST,"broadcastSystemMessage","("+ref(CHAT+"Component")+"Ljava/util/function/Function;Z)V",c->{
            var go=c.newLabel();
            c.aload(0).aload(1).iload(3).invokestatic(HOOK,"systemMessage",mt("("+ref(LIST)+ref(CHAT+"Component")+"Z)Z"))
                .ifne(go).return_().labelBinding(go);
        });
    }
}