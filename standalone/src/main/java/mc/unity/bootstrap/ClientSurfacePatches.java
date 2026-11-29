package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class ClientSurfacePatches {
    private static final String C="net/minecraft/client/", SCREEN=C+"gui/screens/Screen", LISTENER=C+"multiplayer/ClientPacketListener";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.client.ClientSurface");
    private static MethodTypeDesc mt(String s){return MethodTypeDesc.ofDescriptor(s);}
    static void add(TransformPlan p,boolean client){
        String packs="net/minecraft/server/packs/repository/PackRepository",source="net/minecraft/server/packs/repository/RepositorySource";
        p.add(packs,79,"Forge packs","runtime source registration",(cf,model)->{
            int[] hits={0};var built=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<init>"),(b,e)->{
                if(e instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD && f.name().equalsString("sources")){
                    hits[0]++;var set=ClassDesc.of("java.util.concurrent.CopyOnWriteArraySet");int old=b.allocateLocal(TypeKind.REFERENCE);
                    b.astore(old).new_(set).dup().aload(old).invokespecial(set,"<init>",mt("(Ljava/util/Collection;)V"));
                }b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed pack repository source assignment");
            return cf.transformClass(cf.parse(built),ClassTransform.endHandler(c->c.withMethodBody("addPackFinder",mt("(L"+source+";)V"),ClassFile.ACC_PUBLIC,b->b.aload(0)
                .getfield(ClassDesc.ofInternalName(packs),"sources",ClassDesc.of("java.util.Set")).aload(1).invokeinterface(ClassDesc.of("java.util.Set"),"add",mt("(Ljava/lang/Object;)Z")).pop().return_())));
        });
        String player="Lnet/minecraft/server/level/ServerPlayer;",serverListener="net/minecraft/server/network/ServerGamePacketListenerImpl";
        var events=ClassDesc.of("mc.unity.core.Events");
        p.add(serverListener,79,"Unity play lifecycle","connection initialized",(cf,model)->{
            int[] hits={0};var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<init>"),(b,e)->{
                if(e instanceof ReturnInstruction){hits[0]++;b.aload(0).invokestatic(events,"playInit",mt("(L"+serverListener+";)V"));}b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed play listener constructor");return result;
        });
        p.add("net/minecraft/server/players/PlayerList",79,"Unity play lifecycle","respawn completion",(cf,model)->{
            int[] hits={0};var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("respawn") && m.methodType().equalsString("("+player+"ZLnet/minecraft/world/entity/Entity$RemovalReason;)"+player),(b,e)->{
                if(e instanceof ReturnInstruction){hits[0]++;b.dup().aload(1).swap().iload(2).invokestatic(events,"respawned",mt("("+player+player+"Z)V"));}b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed respawn return");return result;
        });
        String fluid="net/minecraftforge/fluids/FluidType",entity="net/minecraft/world/entity/Entity";
        p.add(entity,79,"Forge fluids","entity swim policy",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->
            c.withMethodBody("canSwimInFluidType",mt("(L"+fluid+";)Z"),ClassFile.ACC_PUBLIC,b->b.aload(1).aload(0).invokevirtual(ClassDesc.ofInternalName(fluid),"canSwim",mt("(L"+entity+";)Z")).ireturn()))));
        if(!client)return;
        p.add("net/minecraft/world/item/Item",79,"Forge item extensions","client initialization",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->
            c.withMethodBody("initializeClient",mt("(Ljava/util/function/Consumer;)V"),ClassFile.ACC_PUBLIC,CodeBuilder::return_))));
        ParticleSurface.add(p);
        String modelOwner=C+"renderer/block/dispatch/BlockStateModel";
        var modelType=ClassDesc.ofInternalName(modelOwner);
        String where="L"+C+"renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;";
        String parts="Lnet/minecraft/util/RandomSource;Ljava/util/List;",material="L"+C+"resources/model/sprite/Material$Baked;";
        p.add(modelOwner,79,"NeoForge block model","contextual fallback",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->{
            c.withMethodBody("collectParts",mt("("+where+parts+")V"),ClassFile.ACC_PUBLIC,b->b.aload(0).aload(4).aload(5).invokeinterface(modelType,"collectParts",mt("("+parts+")V")).return_());
            c.withMethodBody("particleMaterial",mt("("+where+")"+material),ClassFile.ACC_PUBLIC,b->b.aload(0).invokeinterface(modelType,"particleMaterial",mt("()"+material)).areturn());
            c.withMethodBody("materialFlags",mt("("+where+")I"),ClassFile.ACC_PUBLIC,b->b.aload(0).invokeinterface(modelType,"materialFlags",mt("()I")).ireturn());
        })));
        p.add(C+"renderer/block/ModelBlockRenderer",79,"NeoForge block model","world tessellation",(cf,m)->{
            int[] hits={0};var out=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("tesselateBlock"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(modelOwner) && i.name().equalsString("collectParts") && i.type().equalsString("("+parts+")V")){
                    hits[0]++;int list=b.allocateLocal(TypeKind.REFERENCE),random=b.allocateLocal(TypeKind.REFERENCE);
                    var vanilla=b.newLabel();var done=b.newLabel();
                    b.astore(list).astore(random).dup().invokestatic(HOOK,"contextual",mt("(L"+modelOwner+";)Z")).ifeq(vanilla)
                     .aload(5).aload(6).aload(7).aload(random).aload(list).invokeinterface(modelType,"collectParts",mt("("+where+parts+")V"))
                     .goto_(done).labelBinding(vanilla).aload(random).aload(list).with(e).labelBinding(done);return;
                }b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed modelOwner tessellation context");return out;
        });


        String disp="Lcom/mojang/brigadier/CommandDispatcher;";
        p.add(LISTENER,79,"NeoForge commands","dispatch and completions",(cf,model)->{
            int[] hits={0,0};
            var result=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().equalsString("handleCommands") || m.methodName().equalsString("sendCommand") || m.methodName().equalsString("sendUnattendedCommand"),(out,element)->{
                if(!(element instanceof CodeModel code)){out.with(element);return;}
                var method=code.parent().orElseThrow().methodName().stringValue();
                boolean[] first={true};out.transformCode(code,(b,e)->{
                    if(!method.equals("handleCommands") && first[0] && e instanceof Instruction){
                        first[0]=false;hits[0]++;var pass=b.newLabel();b.aload(1).invokestatic(HOOK,"execute",mt("(Ljava/lang/String;)Z")).ifeq(pass).return_().labelBinding(pass);
                    }
                    if(method.equals("handleCommands") && e instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD && f.name().equalsString("commands")){
                        hits[1]++;b.aload(0).invokestatic(HOOK,"commands",mt("("+disp+"L"+LISTENER+";)"+disp));
                    }
                    b.with(e);
                });
            }));if(hits[0]!=2||hits[1]!=1)throw new IOException("Changed client command anchors");return result;
        });
        String keyboard=C+"KeyboardHandler", pre=C+"input/PreeditEvent";
        p.add(keyboard,83,"NeoForge IME","preedit",(cf,model)->{
            int[] hits={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("submitPreeditEvent"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.name().equalsString("preeditUpdated") && i.type().equalsString("(L"+pre+";)Z")){
                    hits[0]++;var nativeCall=b.newLabel();var done=b.newLabel();
                    String listener="L"+C+"gui/components/events/GuiEventListener;";
                    b.aload(0).aload(1).invokestatic(HOOK,"preedit",mt("("+listener+"L"+pre+";)Z")).ifeq(nativeCall).pop2().iconst_1().goto_(done)
                     .labelBinding(nativeCall).with(e).dup().ifne(done).aload(0).aload(1).invokestatic(HOOK,"edited",mt("("+listener+"L"+pre+";)V")).labelBinding(done);return;
                }b.with(e);
            }));if(hits[0]!=1)throw new IOException("Missing IME submission");return result;
        });
        String effects=C+"gui/screens/inventory/EffectsInInventory", menu=C+"gui/screens/inventory/AbstractContainerScreen";
        var effect=ClassDesc.of("net.neoforged.neoforge.client.event.ScreenEvent$RenderInventoryMobEffects");
        p.add(effects,83,"NeoForge inventory screen","effect layout",(cf,model)->{
            int[] hits={0};var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("extractRenderState") && m.methodType().equalsString("(L"+C+"gui/GuiGraphicsExtractor;II)V"),(b,e)->{
                b.with(e);
                if(e instanceof StoreInstruction i && i.typeKind()==TypeKind.INT && i.slot()==7){
                    hits[0]++;var done=b.newLabel();var allowed=b.newLabel();var wide=b.newLabel();var store=b.newLabel();int v=b.allocateLocal(TypeKind.REFERENCE);
                    b.aload(0).getfield(ClassDesc.ofInternalName(effects),"screen",ClassDesc.ofInternalName(menu)).iload(5).iload(4)
                        .invokestatic(HOOK,"effects",mt("(L"+SCREEN+";II)"+effect.descriptorString())).astore(v).aload(v).ifnull(done)
                        .aload(v).invokevirtual(effect,"isCanceled",mt("()Z")).ifeq(allowed).return_().labelBinding(allowed)
                        .aload(v).invokevirtual(effect,"getHorizontalOffset",mt("()I")).istore(4).aload(v).invokevirtual(effect,"isCompact",mt("()Z"))
                        .ifeq(wide).bipush(32).goto_(store).labelBinding(wide).iload(5).bipush(7).isub().labelBinding(store).istore(7).labelBinding(done);
                }
            }));if(hits[0]!=1)throw new IOException("Changed inventory layout width");return result;
        });
        var tag=ClassDesc.of("net.minecraftforge.client.event.RenderNameTagEvent");
        String renderer=C+"renderer/entity/EntityRenderer",state=C+"renderer/entity/state/EntityRenderState";
        p.add(renderer,79,"Forge name tags","name and score",(cf,model)->{
            int[] hits={0};int[] slot={-1};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("submitNameDisplay"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.name().equalsString("pushPose")){
                    hits[0]++;slot[0]=b.allocateLocal(TypeKind.REFERENCE);b.with(e).aload(1).aload(0).aload(2).aload(3).aload(4)
                     .invokestatic(HOOK,"nameTag",mt("(L"+state+";L"+renderer+";Lcom/mojang/blaze3d/vertex/PoseStack;L"+C+"renderer/SubmitNodeCollector;L"+C+"renderer/state/level/CameraRenderState;)"+tag.descriptorString())).astore(slot[0]);return;
                }
                if(e instanceof FieldInstruction field && field.opcode()==Opcode.GETFIELD && (field.name().equalsString("scoreText")||field.name().equalsString("nameTag"))){
                    var vanilla=b.newLabel();var done=b.newLabel();
                    b.aload(slot[0]).ifnull(vanilla).pop().aload(slot[0]).invokevirtual(tag,field.name().equalsString("nameTag")?"getContent":"getScoreContent",mt("()Lnet/minecraft/network/chat/Component;"))
                     .goto_(done).labelBinding(vanilla).with(e).labelBinding(done);return;
                }
                b.with(e);
            }));if(hits[0]!=1)throw new IOException("Missing entity name pose");return result;
        });
    }
}
