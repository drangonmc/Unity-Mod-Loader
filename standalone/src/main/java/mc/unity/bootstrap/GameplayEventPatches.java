package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class GameplayEventPatches {
    private static final String W="net/minecraft/world/", P=W+"entity/player/Player",SP="net/minecraft/server/level/ServerPlayer",
        L=W+"entity/LivingEntity", E=W+"entity/Entity", F=W+"effect/MobEffectInstance", ITEM=W+"item/ItemStack",
        DROP=W+"entity/item/ItemEntity",MENU=W+"inventory/AbstractContainerMenu";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.adapter.neoforge.Gameplay50");
    private static String obj(String owner){return "L"+owner+";";}
    private static MethodTypeDesc mt(String desc){return MethodTypeDesc.ofDescriptor(desc);}
    private static void hits(int[] actual,int... expected)throws IOException{
        if(!Arrays.equals(actual,expected))throw new IOException("Changed 26.2 gameplay anchors "+Arrays.toString(actual)+" expected "+Arrays.toString(expected));
    }
    static void add(TransformPlan plan){
        var life=ClassDesc.of("mc.unity.runtime.LifeHooks");
        String mob=W+"entity/Mob";
        plan.add(mob,TransformPlan.Stage.EXTENSIONS, 17,"Living entities","mob targets",(cf,model)->{
            int[] found={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("setTarget"),(code,e)->{
                    if(e instanceof InvokeInstruction call && call.name().equalsString("asValidTarget") && call.type().equalsString("("+obj(L)+")"+obj(L))){
                        found[0]++;
                        code.with(e).aload(0).swap().invokestatic(life,"target",mt("("+obj(mob)+obj(L)+")"+obj(L)));
                    }else code.with(e);
                }));
            hits(found,1);return result;
        });
        plan.add(mob,TransformPlan.Stage.EXTENSIONS, 18,"Living entities","mob item pickup",(cf,model)->{
            int[] found={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("pickUpItem"),new CodeTransform(){
                    public void atStart(CodeBuilder code){
                        found[0]++;var allowed=code.newLabel();
                        code.aload(0).aload(2).invokestatic(life,"denyPickup",mt("("+obj(L)+obj(DROP)+")Z")).ifeq(allowed).return_().labelBinding(allowed);
                    }
                    public void accept(CodeBuilder code,CodeElement e){code.with(e);}
                }));
            hits(found,1);return result;
        });
        plan.add(L,TransformPlan.Stage.EXTENSIONS, 17,"Living entities","capture death XP",(cf,model)->{
            int[] found={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("dropExperience"),(code,e)->{
                    String prefix="(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I";
                    if(e instanceof InvokeInstruction call && call.name().equalsString("award") &&
                            call.owner().asInternalName().equals(W+"entity/ExperienceOrb") && call.type().equalsString(prefix+")V")){
                        found[0]++;code.aload(0).invokestatic(ClassDesc.of("mc.unity.core.LivingFlow"),"deathExperience",mt(prefix+obj(L)+")V"));
                    }else code.with(e);
                }));
            hits(found,1);return result;
        });
        plan.add(L,TransformPlan.Stage.EXTENSIONS, 12,"NeoForge effects","effect lifecycle",(cf,m)->{
            int[] counts=new int[7];
            var output=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(method,el)->{
                if(!(el instanceof CodeModel body)){method.with(el);return;}
                var md=body.parent().orElseThrow();String name=md.methodName().stringValue();
                boolean add=name.equals("addEffect")&&md.methodTypeSymbol().parameterCount()==2;
                if(!(add||Set.of("tickEffects","removeAllEffects","removeEffect").contains(name))){method.with(el);return;}
                method.transformCode(body,new CodeTransform(){
                    boolean effectCast;int effect=-1,policy=-1;Label afterExpiry;
                    public void atStart(CodeBuilder b){
                        if(add)policy=b.allocateLocal(TypeKind.INT);
                        if(name.equals("removeEffect")){
                            counts[5]++;var keep=b.newLabel();b.aload(0).aload(1).invokestatic(HOOK,"removed",mt("("+obj(L)+"Lnet/minecraft/core/Holder;)Z")).ifeq(keep).iconst_0().ireturn().labelBinding(keep);
                        }
                    }
                    public void accept(CodeBuilder b,CodeElement e){
                        if(effectCast && e instanceof StoreInstruction st && st.typeKind()==TypeKind.REFERENCE){
                            effect=st.slot();effectCast=false;b.with(e);
                            if(add){
                                counts[1]++;var ok=b.newLabel();
                                b.aload(0).aload(effect).aload(1).aload(2).invokestatic(HOOK,"added",mt("("+obj(L)+obj(F)+obj(F)+obj(E)+")I"))
                                    .istore(policy).iload(policy).ifge(ok).iconst_0().ireturn().labelBinding(ok);
                            }
                            return;
                        }
                        if(e instanceof TypeCheckInstruction t && t.opcode()==Opcode.CHECKCAST && t.type().asInternalName().equals(F))effectCast=true;
                        if(e instanceof InvokeInstruction i){
                            String target=i.name().stringValue();
                            if(add && target.equals("update") && i.owner().asInternalName().equals(F)){
                                counts[6]++;
                                var skip=b.newLabel();var done=b.newLabel();
                                b.iload(policy).iconst_2().if_icmpeq(skip).with(i).iload(policy).ior().goto_(done)
                                    .labelBinding(skip).pop2().iconst_0().labelBinding(done);return;
                            }
                            if(add&&target.equals("canBeAffected")){
                                counts[0]++;b.aload(2).invokestatic(HOOK,"applicable",mt("("+obj(L)+obj(F)+obj(E)+")Z"));return;
                            }
                            if(name.equals("tickEffects") && target.equals("remove") && i.owner().asInternalName().equals("java/util/Iterator")){
                                counts[2]++;if(effect<0)throw new IllegalStateException("Missing expiry instance");var remove=b.newLabel();afterExpiry=b.newLabel();
                                b.aload(0).aload(effect).invokestatic(HOOK,"expired",mt("("+obj(L)+obj(F)+")Z")).ifeq(remove).pop().goto_(afterExpiry).labelBinding(remove);
                            }
                            if(name.equals("tickEffects") && afterExpiry!=null && target.equals("onEffectsRemoved")){
                                b.with(e).labelBinding(afterExpiry);afterExpiry=null;return;
                            }
                            if(name.equals("removeAllEffects")&&target.equals("newHashMap")){
                                counts[3]++;var nonempty=b.newLabel();b.with(e).dup().aload(0).invokestatic(HOOK,"filterCopy",mt("(Ljava/util/Map;"+obj(L)+")V"))
                                    .dup().invokeinterface(ClassDesc.of("java.util.Map"),"isEmpty",mt("()Z")).ifeq(nonempty).pop().iconst_0().ireturn().labelBinding(nonempty);return;
                            }
                            if(name.equals("removeAllEffects")&&target.equals("clear")){
                                counts[4]++;b.aload(1).invokestatic(HOOK,"removalView",mt("(Ljava/util/Map;Ljava/util/Map;)Ljava/util/Map;")).with(e);return;
                            }
                        }
                        b.with(e);
                    }
                });
            }));hits(counts,1,1,1,1,1,1,1);return output;
        });
        for(String owner:List.of(P,SP)){
            plan.add(owner,TransformPlan.Stage.EXTENSIONS, 12,"NeoForge items","player toss",(cf,m)->{
                int[] c={0};
                var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("drop")
                    && md.methodType().equalsString(owner.equals(P)?"("+obj(ITEM)+"Z)"+obj(DROP):"(Z)V"),(b,e)->{
                    if(e instanceof InvokeInstruction call && call.name().equalsString("drop") && call.type().equalsString("("+obj(ITEM)+"ZZ)"+obj(DROP))){
                        c[0]++;b.invokestatic(HOOK,"toss",mt("("+obj(P)+obj(ITEM)+"ZZ)"+obj(DROP)));
                    }else b.with(e);
                }));hits(c,1);return bytes;
            });
        }
        plan.add(SP,TransformPlan.Stage.EXTENSIONS, 12,"NeoForge toss","approve before vanilla statistics",(cf,m)->{
            int[] count={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("drop") && md.methodType().equalsString("("+obj(ITEM)+"ZZ)"+obj(DROP)),(b,e)->{
                b.with(e);
                if(e instanceof InvokeInstruction i && i.opcode()==Opcode.INVOKESPECIAL && i.name().equalsString("drop") && i.owner().asInternalName().equals(P)){
                    count[0]++;b.aload(0).invokestatic(HOOK,"beforeStats",mt("("+obj(DROP)+obj(P)+")"+obj(DROP)));
                }
            }));hits(count,1);return bytes;
        });
        plan.add(SP,TransformPlan.Stage.EXTENSIONS, 12,"NeoForge menus","successful open and close",(cf,m)->{
            int[] c={0,0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(out,e)->{
                if(!(e instanceof CodeModel body)){out.with(e);return;}
                var name=body.parent().orElseThrow().methodName().stringValue();
                out.transformCode(body,(b,entry)->{
                    b.with(entry);
                    boolean open=name.equals("openMenu") && entry instanceof FieldInstruction field && field.opcode()==Opcode.PUTFIELD && field.name().equalsString("containerMenu")
                        || (name.equals("openHorseInventory") || name.equals("openNautilusInventory")) && entry instanceof InvokeInstruction init && init.name().equalsString("initMenu");
                    boolean close=name.equals("doCloseContainer") && entry instanceof InvokeInstruction call && call.name().equalsString("transferState");
                    if(open||close){c[open?0:1]++;b.aload(0).aload(0).getfield(ClassDesc.ofInternalName(P),"containerMenu",ClassDesc.ofInternalName(MENU)).loadConstant(open?1:0)
                        .invokestatic(HOOK,"menu",mt("("+obj(P)+obj(MENU)+"Z)V"));}
                });
            }));hits(c,3,1);return bytes;
        });
        plan.add(MENU,TransformPlan.Stage.EXTENSIONS, 14,"Forge inventory","stack interaction after vanilla overrides",(cf,m)->{
            int[] hit={0};
            byte[] bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("tryItemClickBehaviourOverride"),(code,e)->{
                if(e instanceof ReturnInstruction r && r.opcode()==Opcode.IRETURN){
                    hit[0]++;
                    var original=code.newLabel();
                    var bus=ClassDesc.of("net.minecraftforge.eventbus.api.bus.CancellableEventBus");
                    code.dup().ifne(original)
                        .getstatic(ClassDesc.of("net.minecraftforge.event.ItemStackedOnOtherEvent"),"BUS",bus)
                        .invokeinterface(bus,"hasListeners",mt("()Z")).ifeq(original).pop().aload(5).aload(4).aload(3).aload(2).aload(1).aload(0)
                        .invokevirtual(ClassDesc.ofInternalName(MENU),"createCarriedSlotAccess",mt("()"+obj(W+"entity/SlotAccess")))
                        .invokestatic(ClassDesc.of("net.minecraftforge.event.ForgeEventFactory"),"onItemStackedOn",
                            mt("("+obj(ITEM)+obj(ITEM)+obj(W+"inventory/Slot")+obj(W+"inventory/ClickAction")+obj(P)+obj(W+"entity/SlotAccess")+")Z"))
                        .labelBinding(original);
                }
                code.with(e);
            }));hits(hit,2);return bytes;
        });
        plan.add(DROP,TransformPlan.Stage.EXTENSIONS, 12,"NeoForge pickup","real inventory insertion",(cf,m)->{
            int[] c={0,0,0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("playerTouch"),CodeTransform.ofStateful(()->new CodeTransform(){
                Label allowed;int before,prior,stack,forge;boolean counted,item;
                public void atStart(CodeBuilder b){allowed=b.newLabel();forge=b.allocateLocal(TypeKind.INT);b.iconst_0().istore(forge);before=b.allocateLocal(TypeKind.REFERENCE);b.aconst_null().astore(before);}
                public void accept(CodeBuilder b,CodeElement e){
                    if(e instanceof StoreInstruction st && counted){prior=st.slot();counted=false;}
                    if(e instanceof StoreInstruction st && item){stack=st.slot();item=false;}
                    if(e instanceof FieldInstruction f && f.opcode()==Opcode.GETFIELD && f.name().equalsString("pickupDelay")){
                        c[0]++;var enabled=b.newLabel();var vanilla=b.newLabel();
                        var eligible=b.newLabel();
                        b.dup().aload(1).invokestatic(ClassDesc.of("net.minecraftforge.event.ForgeEventFactory"),"onItemPickup",
                            mt("("+obj(DROP)+obj(P)+")I")).dup().istore(forge).ifge(eligible).pop().return_().labelBinding(eligible);
                        var tri=ClassDesc.of("net.minecraft.util.TriState");
                        b.dup().aload(1).invokestatic(HOOK,"pickup",mt("("+obj(DROP)+obj(P)+")"+tri.descriptorString())).dup().getstatic(tri,"FALSE",tri)
                            .if_acmpne(enabled).pop2().return_().labelBinding(enabled).getstatic(tri,"TRUE",tri).if_acmpne(vanilla)
                            .pop().aload(1).goto_(allowed).labelBinding(vanilla);
                    }
                    if(e instanceof InvokeInstruction i){
                        var n=i.name().stringValue();
                        if(n.equals("getItem")&&i.type().equalsString("()"+obj(ITEM)))item=true;
                        if(n.equals("getCount")&&c[0]==0)counted=true;
                        if(n.equals("getInventory")){
                            c[1]++;var permitted=b.newLabel();
                            b.labelBinding(allowed).iload(forge).ifne(permitted).aload(1).aload(0)
                                .invokestatic(life,"denyPickup",mt("("+obj(L)+obj(DROP)+")Z")).ifeq(permitted).pop().return_()
                                .labelBinding(permitted);
                        }
                        if(n.equals("add")&&i.owner().asInternalName().equals(W+"entity/player/Inventory")){
                            c[2]++;var skip=b.newLabel();var done=b.newLabel();var add=b.newLabel();var added=b.newLabel();
                            b.dup().invokestatic(HOOK,"copyPickup",mt("("+obj(ITEM)+")"+obj(ITEM))).astore(before)
                                .iload(forge).ifeq(add).pop2().goto_(added).labelBinding(add).with(e).pop().labelBinding(added).iload(prior).aload(stack).invokevirtual(ClassDesc.ofInternalName(ITEM),"getCount",mt("()I")).isub().istore(prior).iload(prior).ifle(skip).aload(0).aload(1).aload(before).invokestatic(HOOK,"picked",mt("("+obj(DROP)+obj(P)+obj(ITEM)+")V"))
                                .iconst_1().goto_(done).labelBinding(skip).iconst_0().labelBinding(done);
                            return;
                        }
                    }
                    b.with(e);
                }
            })));hits(c,1,1,1);return bytes;
        });
    }
}

