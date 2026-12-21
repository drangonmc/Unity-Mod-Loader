package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class WorldProtectionPatches {
    private static final ClassDesc H=ClassDesc.of("mc.unity.runtime.ProtectionHooks"), POS=mc("core.BlockPos"),DIR=mc("core.Direction"),
        LEVEL=mc("world.level.Level"),ACCESS=mc("world.level.LevelAccessor"),SERVER=mc("server.level.ServerLevel"),STATE=mc("world.level.block.state.BlockState"),
        ENTITY=mc("world.entity.Entity"),LIVING=mc("world.entity.LivingEntity"),HANG=mc("world.entity.decoration.BlockAttachedEntity"),
        ITEM=mc("world.entity.item.ItemEntity"),CTX=mc("world.item.context.UseOnContext"),DAMAGE=mc("world.damagesource.DamageSource"),RESULT=mc("world.InteractionResult");
    private static ClassDesc mc(String name){return ClassDesc.of("net.minecraft."+name);}
    private static MethodTypeDesc mt(ClassDesc result,ClassDesc...args){return MethodTypeDesc.of(result,args);}
    private interface Hook {boolean apply(CodeBuilder b,MethodModel m,InvokeInstruction call);}
    private static void patch(TransformPlan plan,String owner,String label,Set<String> methods,int expected,Hook hook){
        plan.add("net/minecraft/"+owner,TransformPlan.Stage.CONNECTION, 5,"Bukkit protection",label,(cf,model)->{
            int[] hits={0};
            byte[] result=cf.transformClass(model,(out,element)->{
                if(element instanceof MethodModel m && methods.contains(m.methodName().stringValue())){
                    out.transformMethod(m,MethodTransform.transformingCode((b,ins)->{
                        if(ins instanceof InvokeInstruction call && hook.apply(b,m,call))hits[0]++;
                        else b.with(ins);
                    }));
                }else out.with(element);
            });
            if(hits[0]!=expected)throw new IOException(owner+" "+label+" anchors "+hits[0]+"/"+expected);
            return result;
        });
    }
    private static int slot(MethodModel m,String name){
        return m.code().orElseThrow().elementStream().filter(LocalVariable.class::isInstance).map(LocalVariable.class::cast)
            .filter(v->v.name().equalsString(name)).mapToInt(LocalVariable::slot).distinct().reduce((a,b)->{throw new IllegalStateException("Ambiguous local "+name);}).orElseThrow();
    }
    static void add(TransformPlan plan){
        plan.add("net/minecraft/SystemReport",TransformPlan.Stage.CONNECTION, 0,"Unity diagnostics","build identity",(cf,model)->{
            int[] hits={0};var report=mc("SystemReport");var out=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<init>"),(b,ins)->{
                if(ins instanceof ReturnInstruction){b.aload(0).ldc("Unity build").invokestatic(ClassDesc.of("mc.unity.bootstrap.Main"),"buildId",mt(CD_String)).invokevirtual(report,"setDetail",mt(CD_void,CD_String,CD_String));hits[0]++;}
                b.with(ins);
            }));if(hits[0]==0)throw new IOException("Missing SystemReport constructor");return out;
        });
        patch(plan,"world/level/block/FireBlock","burn",Set.of("checkBurnOut"),1,(b,m,call)->{
            if(!call.name().equalsString("onCaughtFire") || m.methodTypeSymbol().parameterCount()!=6)return false;
            var go=b.newLabel();b.aload(1).aload(2).aload(6).invokestatic(H,"burn",mt(CD_boolean,LEVEL,POS,DIR)).ifne(go).return_().labelBinding(go).with(call);return true;
        });
        patch(plan,"world/level/block/FireBlock","spread",Set.of("tick"),2,(b,m,call)->{
            if(!call.name().equalsString("setBlock"))return false;
            b.aload(slot(m,"pos")).invokestatic(H,"spread",mt(CD_boolean,SERVER,POS,STATE,CD_int,POS));return true;
        });
        patch(plan,"world/level/material/LavaFluid","ignite",Set.of("randomTick"),2,(b,m,call)->{
            if(!call.name().equalsString("setBlockAndUpdate"))return false;
            b.aload(slot(m,"pos")).invokestatic(H,"lava",mt(CD_boolean,SERVER,POS,STATE,POS));return true;
        });
        for(String item:List.of("FlintAndSteelItem","FireChargeItem"))
            patch(plan,"world/item/"+item,"ignite item",Set.of("useOn"),1,(b,m,call)->{
                if(!call.name().equalsString("canBePlacedAt"))return false;
                int face=b.allocateLocal(TypeKind.REFERENCE),at=b.allocateLocal(TypeKind.REFERENCE);
                var done=b.newLabel();b.astore(face).dup().astore(at).aload(face).with(call).dup().ifeq(done).pop().aload(1).aload(at)
                    .ldc(item.equals("FlintAndSteelItem")?"FLINT_AND_STEEL":"FIREBALL").invokestatic(H,"igniteItem",mt(CD_boolean,CTX,POS,CD_String)).labelBinding(done);
                return true;
            });
        patch(plan,"world/level/material/FlowingFluid","liquid flow",Set.of("spread","spreadToSides"),2,(b,m,call)->{
            if(!call.name().equalsString("spreadTo"))return false;
            int fluid=b.allocateLocal(TypeKind.REFERENCE),face=b.allocateLocal(TypeKind.REFERENCE);
            var allow=b.newLabel();var done=b.newLabel();
            b.astore(fluid).dup().astore(face).aload(fluid).aload(1).aload(2).aload(face).invokestatic(H,"flow",mt(CD_boolean,ACCESS,POS,DIR))
                .ifne(allow).pop2().pop2().pop2().goto_(done).labelBinding(allow).with(call).labelBinding(done);return true;
        });
        patch(plan,"world/level/block/piston/PistonBaseBlock","piston operation",Set.of("triggerEvent"),1,(b,m,call)->{
            if(!call.name().equalsString("getRandom"))return false;
            var allow=b.newLabel();b.aload(1).aload(2).aload(3).iload(4).aload(slot(m,"direction")).invokestatic(H,"piston",mt(CD_boolean,STATE,LEVEL,POS,CD_int,DIR))
                .ifne(allow).iconst_0().ireturn().labelBinding(allow).with(call);return true;
        });
        for(boolean take:List.of(false,true)){
            String goal="world/entity/monster/EnderMan$Enderman"+(take?"Take":"Leave")+"BlockGoal";
            patch(plan,goal,"mob block change",Set.of("tick"),1,(b,m,call)->{
                if(!call.name().equalsString(take?"removeBlock":"setBlock"))return false;
                var allow=b.newLabel();b.aload(0).getfield(mc(goal.replace('/','.')),"enderman",mc("world.entity.monster.EnderMan")).aload(slot(m,"pos"));
                if(take)b.getstatic(mc("world.level.block.Blocks"),"AIR",mc("world.level.block.Block")).invokevirtual(mc("world.level.block.Block"),"defaultBlockState",mt(STATE));
                else b.aload(slot(m,"carried"));
                b.invokestatic(H,"change",mt(CD_boolean,ENTITY,POS,STATE)).ifne(allow).return_().labelBinding(allow).with(call);return true;
            });
        }
        patch(plan,"world/item/HangingEntityItem","place hanging",Set.of("useOn"),1,(b,m,call)->{
            if(!call.name().equalsString("playPlacementSound"))return false;
            var allow=b.newLabel();b.dup().aload(1).invokestatic(H,"hang",mt(CD_boolean,HANG,CTX)).ifne(allow)
                .getstatic(RESULT,"FAIL",mc("world.InteractionResult$Fail")).areturn().labelBinding(allow).with(call);return true;
        });
        patch(plan,"world/entity/decoration/BlockAttachedEntity","remove hanging",Set.of("tick","move","push","hurtServer"),4,(b,m,call)->{
            if(!call.name().equalsString("kill") && !call.name().equalsString("discard"))return false;
            boolean hit=m.methodName().equalsString("hurtServer");var allow=b.newLabel();
            b.aload(0);if(hit)b.aload(2);else b.aconst_null();
            b.ldc(m.methodName().equalsString("tick")?"PHYSICS":hit?"DEFAULT":"PHYSICS").invokestatic(H,"removeHanging",mt(CD_boolean,HANG,DAMAGE,CD_String)).ifne(allow);
            if(hit)b.iconst_1().ireturn();else b.return_();
            b.labelBinding(allow).with(call);return true;
        });
        for(boolean menu : List.of(false,true)){
            String owner=menu ? "world/inventory/AbstractContainerMenu" : "server/level/ServerPlayer";
            var player=mc("world.entity.player.Player");var input=mc("world.inventory.ContainerInput");
            var signature=menu ? mt(CD_void,CD_int,CD_int,input,player) : mt(CD_void,CD_boolean);
            plan.add("net/minecraft/"+owner,TransformPlan.Stage.CONNECTION, 6,"Bukkit protection","return queue admission",(cf,model)->{
                int[] hits={0};
                var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                    m->m.methodName().equalsString(menu?"doClick":"drop") && m.methodTypeSymbol().equals(signature),
                    new CodeTransform(){
                        public void atStart(CodeBuilder b){
                            hits[0]++;var allowed=b.newLabel();
                            if(menu)b.aload(4).iload(1).aload(3);
                            else b.aload(0).iconst_m1().aconst_null();
                            b.invokestatic(H,"blockedDrop",mt(CD_boolean,player,CD_int,input)).ifeq(allowed)
                                .return_().labelBinding(allowed);
                        }
                        public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                    }));
                if(hits[0]!=1)throw new IOException("Changed player drop entry "+owner);
                return bytes;
            });
        }
        patch(plan,"world/inventory/AbstractContainerMenu","menu drop source",Set.of("doClick"),5,(code,method,call)->{
            if(!call.owner().asInternalName().equals("net/minecraft/world/entity/player/Player") || !call.name().equalsString("drop"))return false;
            var proceed=code.newLabel();
            code.aload(0).iload(1).aload(3).invokestatic(H,"menuDrop",mt(CD_boolean,mc("world.entity.player.Player"),
                mc("world.item.ItemStack"),CD_boolean,mc("world.inventory.AbstractContainerMenu"),CD_int,mc("world.inventory.ContainerInput")))
                .ifne(proceed).return_().labelBinding(proceed).aconst_null();
            return true;
        });
        patch(plan,"world/entity/LivingEntity","drop from player",Set.of("drop"),1,(b,m,call)->{
            if(!call.name().equalsString("createItemStackToDrop"))return false;
            var allow=b.newLabel();b.with(call).dup().aload(0).invokestatic(H,"drop",mt(CD_boolean,ITEM,LIVING)).ifne(allow).pop().aconst_null().areturn().labelBinding(allow);return true;
        });
    }
}
