package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.ArrayList;
import static java.lang.constant.ConstantDescs.*;

final class BlockItemPatches {
    private static final ClassDesc STATE=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
    private static final ClassDesc POS=ClassDesc.of("net.minecraft.core.BlockPos");
    private static final ClassDesc DIR=ClassDesc.of("net.minecraft.core.Direction");
    private static final ClassDesc GETTER=ClassDesc.of("net.minecraft.world.level.BlockGetter");
    private static final ClassDesc SIGNAL=ClassDesc.of("net.minecraft.world.level.SignalGetter");
    private static final ClassDesc EXT=ClassDesc.of("mc.unity.core.Extensions$StateBehavior");
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.adapter.common.BlockQueries");
    private static final ClassDesc REACTION=ClassDesc.of("net.minecraft.world.level.material.PushReaction");
    private static final ClassDesc FUEL=ClassDesc.of("net.minecraft.world.level.block.entity.FuelValues");
    private static final ClassDesc RECIPE=ClassDesc.of("net.minecraft.world.item.crafting.RecipeType");
    private static final ClassDesc STACK=ClassDesc.of("net.minecraft.world.item.ItemStack");
    private static final ClassDesc BOOK=ClassDesc.of("net.minecraft.world.inventory.RecipeBookType");

    static void add(TransformPlan plan){
        String base="net/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase";
        plan.add(base,TransformPlan.Stage.EXTENSIONS, 45,"Piston reaction","per-block override",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("getPistonPushReaction") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(REACTION)),(b,e)->{
                if(e instanceof ReturnInstruction){
                    hits[0]++;b.aload(0).checkcast(STATE).invokestatic(HOOK,"piston",MethodTypeDesc.of(REACTION,REACTION,STATE));
                }
                b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed piston reaction query");
            return bytes;
        });
        plan.add("net/minecraft/world/level/block/piston/PistonStructureResolver",TransformPlan.Stage.EXTENSIONS, 45,"Piston adhesion","directional agreement",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(m->
                (m.methodName().equalsString("isSticky") && m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,STATE))) ||
                (m.methodName().equalsString("canStickToEachOther") && m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,STATE,STATE))),
                (method,element)->{
                    if(!(element instanceof CodeModel code)){method.with(element);return;}
                    boolean single=code.parent().orElseThrow().methodName().equalsString("isSticky");
                    hits[single?0:1]++;
                    method.transformCode(code,(c,e)->{
                        if(e instanceof ReturnInstruction){
                            c.aload(0);
                            if(single)c.invokestatic(HOOK,"sticky",MethodTypeDesc.of(CD_boolean,CD_boolean,STATE));
                            else c.aload(1).invokestatic(HOOK,"adhere",MethodTypeDesc.of(CD_boolean,CD_boolean,STATE,STATE));
                        }
                        c.with(e);
                    });
                }));
            if(hits[0]!=1 || hits[1]!=1)throw new IOException("Changed piston resolver predicates");
            return bytes;
        });
        plan.add("net/minecraft/world/level/SignalGetter",TransformPlan.Stage.EXTENSIONS, 45,"Redstone","weak power",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("getSignal") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_int,POS,DIR)),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asSymbol().equals(STATE) && i.name().equalsString("isRedstoneConductor") &&
                        i.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,GETTER,POS))){
                    hits[0]++;b.aload(2).invokeinterface(EXT,"shouldCheckWeakPower",MethodTypeDesc.of(CD_boolean,SIGNAL,POS,DIR));
                }else b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed direct signal check");return bytes;
        });
        analogNotifications(plan);
        itemLifecycle(plan);
        wire(plan);
        fuel(plan);
        durability(plan);
    }

    private static void analogNotifications(TransformPlan plan){
        var level=ClassDesc.of("net.minecraft.world.level.Level");
        var block=ClassDesc.of("net.minecraft.world.level.block.Block");
        plan.add("net/minecraft/world/level/Level",TransformPlan.Stage.EXTENSIONS, 45,"Analog neighbor updates","adjacent and through-conductor",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("updateNeighbourForOutputSignal") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,POS,block)),CodeTransform.ofStateful(()->new CodeTransform(){
                    int at;
                    public void atStart(CodeBuilder b){at=b.allocateLocal(TypeKind.REFERENCE);}
                    public void accept(CodeBuilder b,CodeElement e){
                        if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(level) && call.name().equalsString("getBlockState") &&
                                call.typeSymbol().equals(MethodTypeDesc.of(STATE,POS))){
                            b.dup().astore(at).with(e).dup().aload(0).aload(at).aload(1);
                            if(hits[0]++==0)b.invokestatic(HOOK,"firstAnalog",MethodTypeDesc.of(CD_void,STATE,level,POS,POS));
                            else b.aload(2).invokestatic(HOOK,"secondAnalog",MethodTypeDesc.of(CD_void,STATE,level,POS,POS,block));
                        }else{
                            if(e instanceof ReturnInstruction){
                                hits[1]++;b.aload(0).aload(1).aload(2).invokestatic(HOOK,"verticalAnalog",MethodTypeDesc.of(CD_void,level,POS,block));
                            }
                            b.with(e);
                        }
                    }
                })));
            if(hits[0]!=2||hits[1]!=1)throw new IOException("Changed analog notification traversal");return bytes;
        });
    }
    private static void itemLifecycle(TransformPlan plan){
        var helper=ClassDesc.of("mc.unity.adapter.common.ItemUseExtensions");
        var player=ClassDesc.of("net.minecraft.server.level.ServerPlayer");
        var living=ClassDesc.of("net.minecraft.world.entity.LivingEntity");
        plan.add(player.descriptorString().substring(1,player.descriptorString().length()-1),TransformPlan.Stage.EXTENSIONS, 45,"Item extension","selected stack drop",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("drop") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,CD_boolean)),new CodeTransform(){
                    public void atStart(CodeBuilder b){
                        hits[0]++;var next=b.newLabel();b.aload(0).iload(1).invokestatic(helper,"allowDrop",MethodTypeDesc.of(CD_boolean,player,CD_boolean)).ifne(next).return_().labelBinding(next);
                    }
                    public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                }));
            if(hits[0]!=1)throw new IOException("Changed selected item drop");return bytes;
        });
        plan.add(living.descriptorString().substring(1,living.descriptorString().length()-1),TransformPlan.Stage.EXTENSIONS, 45,"Item extension","end active use",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("stopUsingItem") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void)),new CodeTransform(){
                    public void atStart(CodeBuilder b){hits[0]++;b.aload(0).invokestatic(helper,"stopping",MethodTypeDesc.of(CD_void,living));}
                    public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                }));
            if(hits[0]!=1)throw new IOException("Changed stop using item");return bytes;
        });
    }
    private static void wire(TransformPlan plan){
        String owner="net/minecraft/world/level/block/RedStoneWireBlock";
        plan.add(owner,TransformPlan.Stage.EXTENSIONS, 45,"Redstone wire","straight and vertical connection targets",(cf,model)->{
            int[] count=new int[4];
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("getConnectingSide") &&
                m.methodTypeSymbol().parameterCount()==4,CodeTransform.ofStateful(()->new CodeTransform(){
                int horizontal,vertical,state,side;
                boolean offset;
                public void atStart(CodeBuilder b){
                    horizontal=b.allocateLocal(TypeKind.REFERENCE);vertical=b.allocateLocal(TypeKind.REFERENCE);
                    state=b.allocateLocal(TypeKind.REFERENCE);side=b.allocateLocal(TypeKind.REFERENCE);
                }
                public void accept(CodeBuilder b,CodeElement e){
                    if(!(e instanceof Instruction)){b.with(e);return;}
                    if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(GETTER) && call.name().equalsString("getBlockState") &&
                            call.typeSymbol().equals(MethodTypeDesc.of(STATE,POS))){
                        count[offset?1:0]++;b.dup().astore(offset?vertical:horizontal);
                    }
                    offset=e instanceof InvokeInstruction i && i.owner().asSymbol().equals(POS) &&
                            (i.name().equalsString("above") || i.name().equalsString("below")) && i.typeSymbol().equals(MethodTypeDesc.of(POS));
                    if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals(owner) && call.name().equalsString("shouldConnectTo")){
                        boolean flat=call.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,STATE,DIR));
                        if(!flat && !call.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,STATE)))throw new IllegalStateException("Unrecognized wire predicate");
                        count[flat?2:3]++;
                        if(flat)b.dup2().astore(side).astore(state);else b.dup().astore(state);
                        b.with(e).aload(state).aload(1).aload(flat?horizontal:vertical);
                        if(flat)b.aload(side);else b.aconst_null();
                        b.invokestatic(HOOK,"wire",MethodTypeDesc.of(CD_boolean,CD_boolean,STATE,GETTER,POS,DIR));
                    }else b.with(e);
                }
            })));
            if(!java.util.Arrays.equals(count,new int[]{1,2,1,2}))throw new IOException("Changed wire connection anchors "+java.util.Arrays.toString(count));
            return bytes;
        });
    }
    private static void durability(TransformPlan plan){
        var level=ClassDesc.of("net.minecraft.server.level.ServerLevel");
        var player=ClassDesc.of("net.minecraft.server.level.ServerPlayer");
        var living=ClassDesc.of("net.minecraft.world.entity.LivingEntity");
        var callback=ClassDesc.of("java.util.function.Consumer");
        var hooks=ClassDesc.of("mc.unity.adapter.common.ItemDamageExtensions");
        var oldBreak=MethodTypeDesc.of(CD_void,CD_int,level,player,callback);
        var newBreak=MethodTypeDesc.of(CD_void,CD_int,level,living,callback);
        var generalPlayer=ClassDesc.of("net.minecraft.world.entity.player.Player");
        var without=MethodTypeDesc.of(CD_void,CD_int,generalPlayer);
        var equipped=MethodTypeDesc.of(CD_void,CD_int,living,ClassDesc.of("net.minecraft.world.entity.EquipmentSlot"));
        plan.add("net/minecraft/world/item/ItemStack",TransformPlan.Stage.EXTENSIONS, 46,"Item durability","equipped owner and callback",(cf,model)->{
            int[] hits={0,0,0};
            var methods=ClassTransform.transformingMethods(m->m.methodName().equalsString("hurtAndBreak") ||
                m.methodName().equalsString("hurtWithoutBreaking"),(method,element)->{
                if(!(element instanceof CodeModel body)){method.with(element);return;}
                var desc=body.parent().orElseThrow().methodTypeSymbol();
                if(desc.equals(oldBreak) || desc.equals(without)){
                    method.transformCode(body,new CodeTransform(){
                        public void atStart(CodeBuilder c){
                            c.aload(0).iload(1).aload(2);
                            if(desc.equals(oldBreak)){
                                hits[0]++;c.aload(3).aload(4).invokestatic(hooks,"breaking",MethodTypeDesc.of(CD_int,STACK,CD_int,level,player,callback));
                            }else{
                                hits[1]++;c.invokestatic(hooks,"nonBreaking",MethodTypeDesc.of(CD_int,STACK,CD_int,generalPlayer));
                            }
                            c.istore(1);
                        }
                        public void accept(CodeBuilder c,CodeElement e){c.with(e);}
                    });
                }else if(desc.equals(equipped)){
                    method.transformCode(body,(c,e)->{
                        if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(STACK) &&
                                call.name().equalsString("hurtAndBreak") && call.typeSymbol().equals(oldBreak)){
                            hits[2]++;c.aload(2).invokestatic(hooks,"withOwner",MethodTypeDesc.of(callback,callback,living));
                        }
                        // Preserve vanilla's invocation for other transformers (including wrap operations).
                        c.with(e);
                    });
                }else method.with(element);
            });
            var bytes=cf.transformClass(model,methods.andThen(ClassTransform.endHandler(b->
                b.withMethodBody("hurtAndBreak",newBreak,ClassFile.ACC_PUBLIC,c->c.aload(0).iload(1).aload(2).aload(3).aload(4)
                    .invokestatic(hooks,"hurt",newBreak.insertParameterTypes(0,STACK)).return_()))));
            if(!java.util.Arrays.equals(hits,new int[]{1,1,1}))throw new IOException("Changed native durability paths");return bytes;
        });
    }
    private static void fuel(TransformPlan plan){
        String fuelName="net/minecraft/world/level/block/entity/FuelValues";
        var duration=MethodTypeDesc.of(CD_int,STACK,RECIPE);
        var direct=MethodTypeDesc.of(CD_int,STACK);
        plan.add(fuelName,TransformPlan.Stage.EXTENSIONS, 45,"Forge fuel","base and contextual duration",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,((ClassTransform)(b,e)->{
                if(e instanceof MethodModel m && m.methodName().equalsString("burnDuration") && m.methodTypeSymbol().equals(direct)){
                    hits[0]++;
                    b.withMethod("unityBaseDuration",direct,ClassFile.ACC_PUBLIC,raw->raw.with(m.code().orElseThrow()));
                    b.withMethodBody(m.methodName(),m.methodType(),m.flags().flagsMask(),c->c.aload(0).aload(1).aconst_null().invokevirtual(FUEL,"burnDuration",duration).ireturn());
                }else if(e instanceof MethodModel m && m.methodName().equalsString("isFuel") && m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,STACK))){
                    hits[1]++;b.withMethodBody(m.methodName(),m.methodType(),m.flags().flagsMask(),c->c.aload(0).aload(1).aconst_null()
                        .invokevirtual(FUEL,"isFuel",MethodTypeDesc.of(CD_boolean,STACK,RECIPE)).ireturn());
                }else b.with(e);
            }).andThen(ClassTransform.endHandler(b->{
                var faces=new ArrayList<ClassDesc>();model.interfaces().forEach(f->faces.add(f.asSymbol()));
                faces.add(ClassDesc.of("mc.unity.adapter.forge.ForgeFuel$Values"));b.withInterfaceSymbols(faces);
                b.withMethodBody("burnDuration",duration,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2)
                    .invokestatic(ClassDesc.of("mc.unity.adapter.forge.ForgeFuel"),"duration",MethodTypeDesc.of(CD_int,FUEL,STACK,RECIPE)).ireturn());
                b.withMethodBody("isFuel",MethodTypeDesc.of(CD_boolean,STACK,RECIPE),ClassFile.ACC_PUBLIC,c->{
                    var no=c.newLabel();c.aload(0).aload(1).aload(2).invokevirtual(FUEL,"burnDuration",duration).ifle(no)
                        .iconst_1().ireturn().labelBinding(no).iconst_0().ireturn();
                });
            })));
            if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed fuel value methods");return bytes;
        });
        String menu="net/minecraft/world/inventory/AbstractFurnaceMenu";
        plan.add(menu,TransformPlan.Stage.EXTENSIONS, 45,"Furnace menu","recipe-sensitive fuel slot",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("isFuel") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,STACK)),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asSymbol().equals(FUEL)&&i.name().equalsString("isFuel")){
                    hits[0]++;b.aload(0).getfield(ClassDesc.ofInternalName(menu),"recipeBookType",BOOK)
                        .invokestatic(ClassDesc.of("mc.unity.adapter.forge.ForgeFuel"),"menuFuel",MethodTypeDesc.of(CD_boolean,FUEL,STACK,BOOK));
                }else b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed fuel slot check");return bytes;
        });
    }
}
