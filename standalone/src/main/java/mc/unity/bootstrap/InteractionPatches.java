package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

/** Shared 26.2 action sites. Keep the game's call in place so other transformations still find it. */
final class InteractionPatches {
    private static final ClassDesc EVENTS=ClassDesc.of("mc.unity.adapter.common.InteractionEvents");
    private static final String LEVEL="net/minecraft/world/level/Level", HAND="net/minecraft/world/InteractionHand",
        RESULT="net/minecraft/world/InteractionResult", CONTEXT="net/minecraft/world/item/context/UseOnContext",
        BLOCK="net/minecraft/world/level/block/", STATE=BLOCK+"state/BlockState", POS="net/minecraft/core/BlockPos",
        HIT="net/minecraft/world/phys/BlockHitResult", RANDOM="net/minecraft/util/RandomSource",
        ARROWS="net/minecraft/world/entity/projectile/", PROJECTILE=ARROWS+"Projectile",
        RAY="net/minecraft/world/phys/HitResult", EXPLOSION="net/minecraft/world/level/ServerExplosion";

    static void add(TransformPlan plan){
        pick(plan);
        use(plan);
        movement(plan);
        growing(plan);
        blockActions(plan);
        projectiles(plan);
        explosions(plan);
        effectActions(plan);
    }

    private static void result(CodeBuilder c){
        var next=c.newLabel();
        c.dup().ifnull(next).areturn().labelBinding(next).pop();
    }
    private static void pick(TransformPlan plan){
        String listener="net/minecraft/server/network/ServerGamePacketListenerImpl";
        String reader=ref("net/minecraft/world/level/LevelReader");
        String args=reader+ref(POS)+"Z";
        var bridge=ClassDesc.of("mc.unity.adapter.common.PickedStack");
        entry(plan,BLOCK+"state/BlockBehaviour$BlockStateBase","getCloneItemStack","("+args+")"+ref(ITEM),c->{
            var standard=c.newLabel();
            c.aload(0).aload(1).aload(2).iload(3).invokestatic(bridge,"current",mt("(Ljava/lang/Object;"+args+")"+ref(ITEM)))
                .dup().ifnull(standard).areturn().labelBinding(standard).pop();
        });
        call(plan,listener,"handlePickItemFromBlock",STATE,"getCloneItemStack",1,(c,i)->{
            int data=c.allocateLocal(TypeKind.INT),pos=c.allocateLocal(TypeKind.REFERENCE),
                level=c.allocateLocal(TypeKind.REFERENCE),state=c.allocateLocal(TypeKind.REFERENCE);
            var start=c.newLabel();var done=c.newLabel();var failed=c.newLabel();var next=c.newLabel();
            c.istore(data).astore(pos).astore(level).astore(state)
                .aload(state).aload(pos).aload(level).iload(data).aload(0).getfield(type(listener),"player",type(SP))
                .invokevirtual(type(STATE),"getCloneItemStack",mt("("+ref(POS)+reader+"Z"+ref(PLAYER)+")"+ref(ITEM)))
                .aload(state).aload(level).aload(pos).iload(data)
                .invokestatic(bridge,"enter",mt("("+ref(ITEM)+ref(STATE)+args+")V"))
                .labelBinding(start).aload(state).aload(level).aload(pos).iload(data).with(i).labelBinding(done)
                .invokestatic(bridge,"exit",mt("()V")).goto_(next).labelBinding(failed)
                .invokestatic(bridge,"exit",mt("()V")).athrow().labelBinding(next).exceptionCatchAll(start,done,failed);
        });
    }
    private static void use(TransformPlan plan){
        String hand="("+ref(HAND)+")V";
        plan.add(LIVING,TransformPlan.Stage.GAMEPLAY,18,"Item use","initial duration",(cf,model)->{
            int[] hits={0,0};
            byte[] bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("startUsingItem") && m.methodType().equalsString(hand),
                new CodeTransform(){
                    int pending=-1;
                    public void accept(CodeBuilder c,CodeElement e){
                        if(e instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD &&
                                f.owner().asInternalName().equals(LIVING) && f.name().equalsString("useItem")){
                            hits[0]++;
                            var proceed=c.newLabel();
                            pending=c.allocateLocal(TypeKind.INT);
                            c.dup2().aload(1).invokestatic(EVENTS,"start",mt("("+ref(LIVING)+ref(ITEM)+ref(HAND)+")I"))
                                .istore(pending).iload(pending).ifge(proceed).pop2().return_().labelBinding(proceed);
                        }else if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(ITEM) &&
                                i.name().equalsString("getUseDuration") && i.type().equalsString("("+ref(LIVING)+")I")){
                            hits[1]++;
                            if(pending<0)throw new IllegalStateException("Duration before use");
                            c.pop2().iload(pending);
                            return;
                        }
                        c.with(e);
                    }
                }));
            require(hits,"startUsingItem");
            return bytes;
        });
        plan.add(LIVING,TransformPlan.Stage.GAMEPLAY,18,"Item use","remaining ticks",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("updateUsingItem")&&m.methodType().equalsString("("+ref(ITEM)+")V"),
                new CodeTransform(){
                    Label skip;
                    boolean decrement;
                    public void atStart(CodeBuilder c){
                        skip=c.newLabel();
                        c.aload(0).aload(0).aload(1).invokestatic(EVENTS,"tick",mt("("+ref(LIVING)+ref(ITEM)+")I"))
                            .putfield(type(LIVING),"useItemRemaining",CD_int)
                            .aload(0).getfield(type(LIVING),"useItemRemaining",CD_int).ifle(skip);
                    }
                    public void accept(CodeBuilder c,CodeElement e){
                        if(decrement && e instanceof Instruction){
                            if(!(e instanceof BranchInstruction branch) || branch.opcode()!=Opcode.IFNE)
                                throw new IllegalStateException("Unrecognized item countdown");
                            hits[1]++;
                            c.ifgt(branch.target());decrement=false;
                            return;
                        }
                        c.with(e);
                        if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(ITEM) && i.name().equalsString("onUseTick")){
                            hits[0]++;c.labelBinding(skip);
                        }
                        if(e instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD && f.name().equalsString("useItemRemaining"))
                            decrement=true;
                    }
                }));
            require(hits,"updateUsingItem");
            return bytes;
        });
        call(plan,LIVING,"releaseUsingItem",ITEM,"releaseUsing",1,(c,i)->{
            var release=c.newLabel();var done=c.newLabel();
            // The receiver and arguments remain in place; only the release is cancellable.
            c.aload(0).aload(0).getfield(type(LIVING),"useItem",type(ITEM)).aload(0)
                .getfield(type(LIVING),"useItemRemaining",CD_int)
                .invokestatic(EVENTS,"stop",mt("("+ref(LIVING)+ref(ITEM)+"I)Z"))
                .ifeq(release).pop2().pop2().goto_(done).labelBinding(release).with(i).labelBinding(done);
        });
        for(boolean levels:new boolean[]{true,false})
            entry(plan,PLAYER,levels?"giveExperienceLevels":"giveExperiencePoints","(I)V",c->{
                var proceed=c.newLabel();
                c.aload(0).iload(1).loadConstant(levels?1:0)
                    .invokestatic(EVENTS,"experience",mt("("+ref(PLAYER)+"IZ)I"))
                    .istore(1).iload(1).ifne(proceed).return_().labelBinding(proceed);
            });
        String args=ref(LEVEL)+ref(PLAYER)+ref(HAND)+ref(HIT);
        entry(plan,BLOCK+"state/BlockBehaviour$BlockStateBase","useItemOn","("+ref(ITEM)+args+")"+ref(RESULT),
            c->result(c.aload(1).aload(2).aload(3).aload(4).aload(5).invokestatic(EVENTS,"block",mt("("+ref(ITEM)+args+")"+ref(RESULT)))));
        String after="("+ref(CONTEXT)+")"+ref(RESULT);
        entry(plan,ITEM,"useOn",after,c->result(c.aload(1).invokestatic(EVENTS,"after",mt(after))));
    }

    private static void movement(TransformPlan plan){
        String transition=ref("net/minecraft/world/level/portal/TeleportTransition");
        for(String target:List.of(ENTITY,SP))
            entry(plan,target,"teleport","("+transition+")"+ref(target),c->{
                var ok=c.newLabel();
                c.aload(0).aload(1).invokestatic(EVENTS,"travel",mt("("+ref(ENTITY)+transition+")Z"))
                    .ifne(ok).aconst_null().areturn().labelBinding(ok);
            });
        String sender="net/minecraft/server/network/PlayerChunkSender",map="net/minecraft/server/level/ChunkMap",
            connection="net/minecraft/server/network/ServerGamePacketListenerImpl",
            chunk=ref("net/minecraft/world/level/chunk/LevelChunk"),pos=ref("net/minecraft/world/level/ChunkPos");
        call(plan,map,"markChunkPendingToSend",sender,"markChunkPendingToSend",1,(c,i)->
            c.with(i).aload(0).aload(1).invokestatic(EVENTS,"watch",mt("("+ref(SP)+chunk+")V")));
        String record="net/minecraft/world/level/chunk/storage/SerializableChunkData",
            raw=ref("net/minecraft/world/level/chunk/ChunkAccess");
        var bus=ClassDesc.of("net.neoforged.bus.api.IEventBus");
        var forge=ClassDesc.of("net.neoforged.neoforge.common.NeoForge");
        var post=mt("(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;");
        for(boolean save:new boolean[]{false,true}){
            var event=ClassDesc.of("net.neoforged.neoforge.event.level.ChunkDataEvent$"+(save?"Save":"Load"));
            String method=save?"save":"lambda$scheduleChunkLoad$3";
            plan.add(map,TransformPlan.Stage.GAMEPLAY,18,"Chunk data events",method+" result store",(cf,model)->{
                int[] matches={0};
                var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(method),
                    new CodeTransform(){
                        boolean pending;
                        public void accept(CodeBuilder c,CodeElement item){
                            c.with(item);
                            if(!(item instanceof Instruction))return;
                            if(!pending){
                                pending=item instanceof InvokeInstruction call && call.owner().asInternalName().equals(record) &&
                                    call.name().equalsString(save?"copyOf":"read");
                                return;
                            }
                            pending=false;
                            if(!(item instanceof StoreInstruction value) || value.typeKind()!=TypeKind.REFERENCE)
                                throw new IllegalStateException("Missing chunk data store after "+method);
                            matches[0]++;
                            // Reuse the game local. Local-capture mixins require a single serialized snapshot.
                            var done=c.newLabel();
                            c.ldc(event).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.NeoBus"),"clientEvent",mt("(Ljava/lang/Class;)Z"))
                                .ifeq(done).getstatic(forge,"EVENT_BUS",bus).new_(event).dup();
                            if(save)c.aload(1).aload(0).getfield(type(map),"level",type(SERVER)).aload(value.slot())
                                .invokespecial(event,"<init>",mt("("+raw+"Lnet/minecraft/world/level/LevelAccessor;"+ref(record)+")V"));
                            else c.aload(value.slot()).aload(2).invokevirtual(ClassDesc.of("java.util.Optional"),"get",mt("()Ljava/lang/Object;"))
                                .checkcast(type(record)).invokespecial(event,"<init>",mt("("+raw+ref(record)+")V"));
                            c.invokeinterface(bus,"post",post).pop().labelBinding(done);
                        }
                    }));
                if(matches[0]!=1)throw new IOException("Unexpected chunk data stores for "+method);
                return bytes;
            });
        }
        call(plan,map,"dropChunk",sender,"dropChunk",1,(c,i)->
            c.with(i).aload(0).aload(1).invokestatic(EVENTS,"unwatch",mt("("+ref(SP)+pos+")V")));
        call(plan,sender,"sendChunk",connection,"send",1,(c,i)->
            c.with(i).aload(0).aload(1).aload(2).invokestatic(EVENTS,"sent",mt("("+ref(connection)+ref(SERVER)+chunk+")V")));
    }

    private static void blockActions(TransformPlan plan){
        String note=BLOCK+"NoteBlock",args=ref(STATE)+ref(LEVEL)+ref(POS);
        call(plan,note,"useWithoutItem",STATE,"cycle",1,(c,i)->{
            var valid=c.newLabel();
            c.with(i).aload(1).aload(2).aload(3).invokestatic(EVENTS,"tune",mt("(Ljava/lang/Object;"+args+")"+ref(STATE)))
                .dup().ifnonnull(valid).pop().getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn().labelBinding(valid);
        });
        entry(plan,note,"triggerEvent","("+args+"II)Z",c->{
            var valid=c.newLabel();
            c.aload(1).aload(2).aload(3).invokestatic(EVENTS,"play",mt("("+args+")"+ref(STATE)))
                .astore(1).aload(1).ifnonnull(valid).iconst_0().ireturn().labelBinding(valid);
        });
        String meal="net/minecraft/world/item/BoneMealItem";
        var apply=mt("("+ref(ITEM)+ref(LEVEL)+ref(POS)+ref(PLAYER)+")Z");
        plan.add(meal,TransformPlan.Stage.GAMEPLAY,18,"Fertilizer","applyBonemeal",(cf,model)->
            cf.transformClass(model,ClassTransform.endHandler(c->c.withMethodBody("applyBonemeal",apply,
                ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC,code->code.aload(0).aload(1).aload(2).aload(3)
                    .invokestatic(EVENTS,"fertilize",apply).ireturn()))));
        call(plan,meal,"useOn",meal,"growCrop",1,(c,i)->c.aload(1).invokevirtual(type(CONTEXT),"getPlayer",
            mt("()"+ref(PLAYER))).invokestatic(type(meal),"applyBonemeal",apply));
        String lava="net/minecraft/world/level/material/LavaFluid",access="net/minecraft/world/level/LevelAccessor";
        var factory=ClassDesc.of("net.minecraftforge.event.ForgeEventFactory");
        var fluid=mt("("+ref(access)+ref(POS)+ref(POS)+ref(STATE)+")"+ref(STATE));
        call(plan,lava,"randomTick",SERVER,"setBlockAndUpdate",2,(c,i)->{
            int state=c.allocateLocal(TypeKind.REFERENCE);
            c.astore(state).dup2().aload(2).aload(state).invokestatic(factory,"fireFluidPlaceBlockEvent",fluid).with(i);
        });
        call(plan,lava,"spreadTo",access,"setBlock",1,(c,i)->{
            int state=c.allocateLocal(TypeKind.REFERENCE),flags=c.allocateLocal(TypeKind.INT);
            c.istore(flags).astore(state).dup2().aload(2).aload(state).invokestatic(factory,"fireFluidPlaceBlockEvent",fluid)
                .iload(flags).with(i);
        });
    }

    private static void growing(TransformPlan plan){
        String crop=BLOCK+"CropBlock",args=ref(SERVER)+ref(POS)+ref(STATE);
        call(plan,crop,"randomTick",RANDOM,"nextInt",1,(c,i)->
            c.with(i).aload(2).aload(3).aload(1).invokestatic(EVENTS,"growth",mt("(I"+args+")I")));
        call(plan,crop,"randomTick",SERVER,"setBlock",1,(c,i)->
            c.with(i).dup().aload(2).aload(3).aload(1).invokestatic(EVENTS,"grew",mt("(Z"+args+")V")));
        String holder="net/minecraft/core/Holder",event="net/neoforged/neoforge/event/level/BlockGrowFeatureEvent";
        plan.add(BLOCK+"grower/TreeGrower",TransformPlan.Stage.GAMEPLAY,18,"Feature placement","growTree substitutions",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("growTree"),(c,e)->{
                c.with(e);
                if(e instanceof TypeCheckInstruction t && t.opcode()==Opcode.CHECKCAST && t.type().asInternalName().equals(holder)){
                    hits[0]++;
                    var original=c.newLabel();var allowed=c.newLabel();var done=c.newLabel();
                    c.dup().aload(1).aload(3).aload(5).invokestatic(EVENTS,"feature",
                        mt("("+ref(holder)+ref(SERVER)+ref(POS)+ref(RANDOM)+")"+ref(event)))
                        .dup().ifnull(original).dup().invokevirtual(type(event),"isCanceled",mt("()Z"))
                        .ifeq(allowed).pop2().iconst_0().ireturn().labelBinding(allowed).swap().pop()
                        .invokevirtual(type(event),"getFeature",mt("()"+ref(holder))).goto_(done)
                        .labelBinding(original).pop().labelBinding(done);
                }
            }));
            if(hits[0]!=2)throw new IOException("Unexpected normal/mega tree calls "+hits[0]);
            return bytes;
        });
    }

    private static void projectiles(TransformPlan plan){
        String bow="net/minecraft/world/item/BowItem";
        plan.add(bow,TransformPlan.Stage.GAMEPLAY,18,"Bow events","ammunition and charge",(cf,model)->{
            int[] hits={0,0};
            var use=ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("use"),(c,e)->{
                c.with(e);
                if(e instanceof StoreInstruction save && save.typeKind()==TypeKind.INT){
                    hits[0]++;
                    result(c.aload(1).aload(2).aload(3).iload(save.slot())
                        .invokestatic(EVENTS,"nock",mt("("+ref(LEVEL)+ref(PLAYER)+ref(HAND)+"Z)"+ref(RESULT))));
                }
            });
            var loose=ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("releaseUsing"),(c,e)->{
                c.with(e);
                if(e instanceof Instruction op && op.opcode()==Opcode.ISUB){
                    hits[1]++;
                    var ok=c.newLabel();
                    c.aload(1).aload(2).aload(3).invokestatic(EVENTS,"release",
                        mt("(I"+ref(ITEM)+ref(LEVEL)+ref(LIVING)+")I"))
                        .dup().ifge(ok).pop().iconst_0().ireturn().labelBinding(ok);
                }
            });
            var bytes=cf.transformClass(cf.parse(cf.transformClass(model,use)),loose);
            require(hits,"BowItem");
            return bytes;
        });
        for(String name:List.of("ThrowableProjectile","hurtingprojectile/AbstractHurtingProjectile",
                "ShulkerBullet","FireworkRocketEntity","LlamaSpit","FishingHook")){
            call(plan,ARROWS+name,name.equals("FishingHook")?"checkCollision":"tick",ARROWS+"ProjectileUtil",
                "getHitResultOnMoveVector",name.equals("FireworkRocketEntity")?2:1,
                (c,i)->c.with(i).aload(0).invokestatic(EVENTS,"collision",mt("("+ref(RAY)+ref(PROJECTILE)+")"+ref(RAY))));
        }
        String arrow=ARROWS+"arrow/AbstractArrow";
        plan.add(arrow,TransformPlan.Stage.GAMEPLAY,18,"Arrow collisions","stop piercing",(cf,model)->{
            if(model.methods().stream().noneMatch(m->m.methodName().equalsString("setPierceLevel") && m.methodType().equalsString("(B)V")))
                throw new IOException("Missing arrow pierce setter");
            int[] hits={0,0};
            var shape=((ClassTransform)(c,e)->{if(!(e instanceof Interfaces))c.with(e);})
                .andThen(ClassTransform.endHandler(c->{
                    var faces=new ArrayList<ClassDesc>();
                    model.interfaces().forEach(i->faces.add(i.asSymbol()));
                    faces.add(EVENTS.nested("PierceControl"));
                    c.withInterfaceSymbols(faces).withMethodBody("unityStopPiercing",mt("()V"),
                        ClassFile.ACC_PUBLIC|ClassFile.ACC_SYNTHETIC,b->b.aload(0).iconst_0()
                            .invokevirtual(type(arrow),"setPierceLevel",mt("(B)V")).return_());
                }));
            var hit=ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("stepMoveAndHit"),(c,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(arrow)){
                    boolean group=i.name().equalsString("hitTargetsOrDeflectSelf");
                    if(group || i.name().equalsString("hitTargetOrDeflectSelf")){
                        hits[group?1:0]++;
                        var ok=c.newLabel();
                        c.dup2().invokestatic(EVENTS,group?"arrowGroup":"impact",
                            mt("("+ref(PROJECTILE)+(group?"Ljava/util/Collection;":ref(RAY))+")Z"))
                            .ifne(ok).pop2().return_().labelBinding(ok);
                    }
                }
                c.with(e);
            });
            var bytes=cf.transformClass(cf.parse(cf.transformClass(model,hit)),shape);
            require(hits,"arrow impact");
            return bytes;
        });
    }

    private static void effectActions(TransformPlan plan){
        String commands="net/minecraft/server/commands/EffectCommands";
        var events=ClassDesc.of("mc.unity.runtime.EffectActions");
        for(String[] phase:new String[][]{{"giveEffect","addEffect","commandAdd"},{"clearEffects","removeAllEffects","commandClear"},
                {"clearEffect","removeEffect","commandRemove"}}){
            call(plan,commands,phase[0],LIVING,phase[1],1,(c,i)->
                c.invokestatic(events,phase[2],i.typeSymbol().insertParameterTypes(0,type(LIVING))));
        }
        call(plan,"net/minecraft/world/entity/item/PrimedTnt","explode",LEVEL,"explode",1,(c,i)->
            c.invokestatic(events,"tnt",i.typeSymbol().insertParameterTypes(0,type(LEVEL))));
        String creeper="net/minecraft/world/entity/monster/Creeper";
        var owner=type(creeper);
        var blast=ClassDesc.of("mc.unity.api.PluginHost$Blast");
        plan.add(creeper,TransformPlan.Stage.PLUGIN_API,10,"Bukkit explosion priming","creeper fuse",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("explodeCreeper"),new CodeTransform(){
                    int prime=-1;
                    public void accept(CodeBuilder c,CodeElement e){
                        if(e instanceof StoreInstruction st && st.typeKind()==TypeKind.FLOAT){
                            hits[0]++;
                            prime=c.allocateLocal(TypeKind.REFERENCE);
                            var ok=c.newLabel();
                            var sync=ClassDesc.of("net.minecraft.network.syncher.SynchedEntityData");
                            var key=ClassDesc.of("net.minecraft.network.syncher.EntityDataAccessor");
                            c.with(e).aload(0).aload(0).getfield(owner,"explosionRadius",CD_int).i2f().fload(st.slot()).fmul().iconst_0()
                                .invokestatic(events,"prime",MethodTypeDesc.of(blast,type(ENTITY),CD_float,CD_boolean))
                                .astore(prime).aload(prime).ifnonnull(ok).aload(0).iconst_0().putfield(owner,"swell",CD_int)
                                .aload(0).invokevirtual(owner,"getEntityData",MethodTypeDesc.of(sync)).getstatic(owner,"DATA_IS_IGNITED",key)
                                .getstatic(CD_Boolean,"FALSE",CD_Boolean).invokevirtual(sync,"set",MethodTypeDesc.of(CD_void,key,CD_Object))
                                .return_().labelBinding(ok);
                            return;
                        }
                        if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(SERVER) && i.name().equalsString("explode")){
                            if(prime<0)throw new IllegalStateException("Missing explosion multiplier");
                            hits[1]++;
                            int typeSlot=c.allocateLocal(TypeKind.REFERENCE);
                            c.astore(typeSlot).pop().aload(prime).invokevirtual(blast,"radius",mt("()F"))
                                .aload(prime).invokevirtual(blast,"fire",mt("()Z")).aload(typeSlot)
                                .invokevirtual(type(SERVER),"explode",i.typeSymbol().insertParameterTypes(5,CD_boolean));
                            return;
                        }
                        c.with(e);
                    }
                }));
            require(hits,"explosion priming");
            return bytes;
        });
    }
    private static void explosions(TransformPlan plan){
        // Abort before the packet loop as well as the world mutation.
        call(plan,SERVER,"explode",EXPLOSION,"explode",1,(c,i)->{
            var ok=c.newLabel();
            c.dup().invokestatic(EVENTS,"blast",mt("("+ref(EXPLOSION)+")Z"))
                .ifeq(ok).pop().return_().labelBinding(ok).with(i);
        });
        // The entity query and the block loop use the same mutable list, scoped to this explosion.
        plan.add(EXPLOSION,TransformPlan.Stage.GAMEPLAY,18,"Explosion events","detonation lists",(cf,model)->{
            int[] hits={0,0,0};
            var blocks=ClassDesc.of("java.util.List");var owner=type(EXPLOSION);
            var store=ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("explode"),(c,e)->{
                c.with(e);
                if(e instanceof InvokeInstruction i && i.name().equalsString("calculateExplodedPositions")){
                    hits[0]++;
                    c.dup().aload(0).swap().putfield(owner,"unityAffectedBlocks",blocks);
                }
                if(e instanceof InvokeInstruction i && i.name().equalsString("hurtEntities")){
                    hits[1]++;
                    c.aload(0).aconst_null().putfield(owner,"unityAffectedBlocks",blocks);
                }
            });
            var dispatch=ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("hurtEntities"),(c,e)->{
                c.with(e);
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(SERVER) && i.name().equalsString("getEntities")){
                    hits[2]++;
                    c.aload(0).aload(0).getfield(owner,"unityAffectedBlocks",blocks)
                        .invokestatic(EVENTS,"detonate",MethodTypeDesc.of(blocks,blocks,owner,blocks));
                }
            });
            var bytes=cf.transformClass(cf.parse(cf.transformClass(cf.parse(cf.transformClass(model,store)),dispatch)),ClassTransform.endHandler(c->
                c.withField("unityAffectedBlocks",blocks,ClassFile.ACC_PRIVATE|ClassFile.ACC_SYNTHETIC)));
            require(hits,"ServerExplosion");
            return bytes;
        });
    }
    private static void require(int[] hits,String name)throws IOException{
        for(int count:hits)if(count!=1)throw new IOException(name+" unexpected anchors "+Arrays.toString(hits));
    }
}
