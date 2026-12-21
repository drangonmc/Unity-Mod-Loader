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
        ContentHooks55.add(p);
        GameplayHooks60.add(p);
        PlatformEvents60.add(p,client);
        ChunkEntityPatches.add(p);
        PlatformLifecyclePatches.add(p,client);
        StoragePatches.add(p,client);
        if(client)TooltipPatches.add(p);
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
        p.add("net/minecraft/resources/FileToIdConverter",79,"Unity conditional data","resolve selected JSON",(cf,model)->{
            int[] hits={0};var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("listMatchingResources"),(code,element)->{
                if(element instanceof ReturnInstruction){hits[0]++;code.aload(1).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.ConditionalData"),"select",mt("(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"));}
                code.with(element);
            }));if(hits[0]!=1)throw new IOException("Changed resource listing return");return result;
        });
        if (!client) p.add("net/minecraft/server/MinecraftServer", 78, "Bukkit POSTWORLD", "loadLevel()V", (cf, model) -> {
            var server = model.thisClass().asSymbol();
            if (model.fields().stream().noneMatch(f -> f.fieldName().equalsString("nextTickTimeNanos") && f.fieldType().equalsString("J")))
                throw new IOException("Missing 26.2 server tick deadline");
            int[] hits = {0};
            var bytes = cf.transformClass(model, ClassTransform.transformingMethodBodies(
                m -> m.methodName().equalsString("loadLevel") && m.methodType().equalsString("()V"), (code, element) -> {
                    if (element instanceof ReturnInstruction) {
                        hits[0]++;
                        code.aload(0).invokestatic(ClassDesc.of("mc.unity.runtime.ServerHooks"), "pluginWorldsReady",
                            mt("(Lnet/minecraft/server/MinecraftServer;)V"));
                        // Disk migrations belong to startup. Arm the first tick deadline after plugin startup returns.
                        code.aload(0).invokestatic(ClassDesc.of("net.minecraft.util.Util"), "getNanos", mt("()J"))
                            .putfield(server, "nextTickTimeNanos", ConstantDescs.CD_long);
                    }
                    code.with(element);
                }));
            if (hits[0] != 1) throw new IOException("Expected one 26.2 loadLevel completion");
            return bytes;
        });
        String level="net/minecraft/world/level/Level",pos="Lnet/minecraft/core/BlockPos;",chunk="net/minecraft/world/level/chunk/LightChunk";
        var lights=ClassDesc.of("mc.unity.core.AuxiliaryLights");String manager="Lnet/neoforged/neoforge/common/world/AuxiliaryLightManager;",sourceType="L"+chunk+"Getter;";
        p.add(level,79,"NeoForge auxiliary light","per-chunk light manager",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->
            c.withMethodBody("getAuxLightManager",mt("("+pos+")"+manager),ClassFile.ACC_PUBLIC,code->code.aload(0).aload(1).invokestatic(lights,"get",mt("(L"+level+";"+pos+")"+manager)).areturn()))));
        p.add("net/minecraft/world/level/lighting/BlockLightEngine",79,"NeoForge auxiliary light","emission and propagation",(cf,model)->{
            int[] hits={0,0};
            var data=cf.transformClass(model,ClassTransform.transformingMethods(method->true,(target,el)->{
                if(!(el instanceof CodeModel body)){target.with(el);return;}String name=body.parent().orElseThrow().methodName().stringValue();
                target.transformCode(body,(code,e)->{
                    if(e instanceof InvokeInstruction call && call.name().equalsString("getLightEmission") && call.type().equalsString("()I")){
                        hits[0]++;code.with(e).aload(0).getfield(ClassDesc.of("net.minecraft.world.level.lighting.LightEngine"),"chunkSource",ClassDesc.ofDescriptor(sourceType));
                        if(name.equals("getEmission"))code.lload(1);else code.aload(1).invokevirtual(ClassDesc.of("net.minecraft.core.BlockPos"),"asLong",mt("()J"));
                        code.invokestatic(lights,"emission",mt("(I"+sourceType+"J)I"));return;
                    }
                    if(e instanceof InvokeInstruction call && call.name().equalsString("findBlockLightSources")){
                        hits[1]++;code.invokestatic(lights,"scan",mt("(L"+chunk+";Ljava/util/function/BiConsumer;)V"));return;
                    }code.with(e);
                });
            }));if(hits[0]!=2 || hits[1]!=1)throw new IOException("Changed block light propagation");return data;
        });
        String playerList="net/minecraft/server/players/PlayerList",profile="Lnet/minecraft/server/players/NameAndId;";
        p.add(playerList,86,"Forge player permissions","operator role changes",(cf,model)->{
            int[] hits={0};var result=cf.transformClass(model,ClassTransform.transformingMethods(m->
                m.methodName().equalsString("op") && m.methodType().equalsString("("+profile+"Ljava/util/Optional;Ljava/util/Optional;)V")
                || m.methodName().equalsString("deop") && m.methodType().equalsString("("+profile+")V"),(out,el)->{
                    if(!(el instanceof CodeModel code)){out.with(el);return;}
                    hits[0]++;boolean op=code.parent().orElseThrow().methodName().equalsString("op");boolean[] first={true};
                    out.transformCode(code,(b,e)->{
                        if(first[0] && e instanceof Instruction){first[0]=false;var ok=b.newLabel();b.aload(0).aload(1);
                            if(op)b.aload(2).iconst_1();else b.aconst_null().iconst_0();
                            b.invokestatic(ClassDesc.of("net.minecraftforge.event.entity.player.PermissionsChangedEvent"),"changing",mt("(L"+playerList+";"+profile+"Ljava/util/Optional;Z)Z")).ifeq(ok).return_().labelBinding(ok);
                        }b.with(e);
                    });
                }));if(hits[0]!=2)throw new IOException("Changed operator role methods");return result;
        });
        String bstate="net/minecraft/world/level/block/state/BlockState",block="net/minecraft/world/level/block/Block",getter="Lnet/minecraft/world/level/BlockGetter;";
        p.add(block,79,"Forge block extensions","world light emission",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->
            c.withMethodBody("getLightEmission",mt("(L"+bstate+";"+getter+pos+")I"),ClassFile.ACC_PUBLIC,b->b.aload(1).invokevirtual(ClassDesc.ofInternalName(bstate),"getLightEmission",mt("()I")).ireturn()))));
        p.add(bstate,79,"Forge block state extensions","context light emission",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->
            c.withMethodBody("getLightEmission",mt("("+getter+pos+")I"),ClassFile.ACC_PUBLIC,b->b.aload(0).invokevirtual(ClassDesc.ofInternalName(bstate),"getBlock",mt("()L"+block+";"))
                .aload(0).aload(1).aload(2).invokevirtual(ClassDesc.ofInternalName(block),"getLightEmission",mt("(L"+bstate+";"+getter+pos+")I")).ireturn()))));
        if(!client)return;
        ClientExtractionPatches.add(p);
        ModelRegistrationPatches.add(p);
        for(var property:java.util.Map.of("numeric/RangeSelectItemModelProperties","rangeProperties","conditional/ConditionalItemModelProperties","conditionalProperties","select/SelectItemModelProperties","selectProperties").entrySet()){
        String range=C+"renderer/item/properties/"+property.getKey();
        p.add(range,182,"NeoForge item model properties","bootstrap",(cf,model)->{
            int[] hits={0};var mapper=ClassDesc.of("net.minecraft.util.ExtraCodecs$LateBoundIdMapper");
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("bootstrap") && m.methodType().equalsString("()V"),(b,e)->{
                if(e instanceof ReturnInstruction){
                    hits[0]++;b.getstatic(ClassDesc.ofInternalName(range),"ID_MAPPER",mapper)
                        .invokestatic(ClassDesc.of("mc.unity.client.MachineModels"),property.getValue(),MethodTypeDesc.of(CD_void,mapper));
                }
                b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed item model property bootstrap");return bytes;
        });
        }
        p.add(C+"player/AbstractClientPlayer",182,"NeoForge player FOV","getFieldOfViewModifier",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("getFieldOfViewModifier") && m.methodType().equalsString("(ZF)F"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals("net/minecraft/util/Mth") && i.name().equalsString("lerp") && i.type().equalsString("(FFF)F")){
                    hits[0]++;int mod=b.allocateLocal(TypeKind.FLOAT),scale=b.allocateLocal(TypeKind.FLOAT);
                    b.fstore(mod).pop().fstore(scale).aload(0).fload(mod).fload(scale)
                       .invokestatic(ClassDesc.of("net.neoforged.neoforge.client.ClientHooks"),"getFieldOfViewModifier",mt("(Lnet/minecraft/world/entity/player/Player;FF)F"));
                }else b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed FOV interpolation");return bytes;
        });

        p.add("net/minecraft/world/item/Item",79,"Forge item extensions","client initialization",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->
            c.withMethodBody("initializeClient",mt("(Ljava/util/function/Consumer;)V"),ClassFile.ACC_PUBLIC,CodeBuilder::return_))));
        ParticleSurface.add(p);
        String modelOwner=C+"renderer/block/dispatch/BlockStateModel";
        var modelType=ClassDesc.ofInternalName(modelOwner);
        String where="L"+C+"renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;";
        String parts="Lnet/minecraft/util/RandomSource;Ljava/util/List;",material="L"+C+"resources/model/sprite/Material$Baked;";
        p.add(modelOwner,79,"NeoForge block model","contextual fallback",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->{
            var faces=new java.util.ArrayList<ClassDesc>();m.interfaces().forEach(face->faces.add(face.asSymbol()));
            faces.add(ClassDesc.of("net.minecraftforge.client.extensions.IForgeBlockStateModel"));
            faces.add(ClassDesc.of("mc.unity.api.client.BlockRenderLayers$ContextModel"));
            c.withInterfaceSymbols(faces);
            String modelData="Lnet/minecraftforge/client/model/data/ModelData;";
            c.withMethodBody("collectParts",mt("("+parts+modelData+")V"),ClassFile.ACC_PUBLIC,b->b.aload(0).aload(1).aload(2).invokeinterface(modelType,"collectParts",mt("("+parts+")V")).return_());
            c.withMethodBody("particleMaterial",mt("("+modelData+")"+material),ClassFile.ACC_PUBLIC,b->b.aload(0).invokeinterface(modelType,"particleMaterial",mt("()"+material)).areturn());
            c.withMethodBody("collectParts",mt("("+where+parts+")V"),ClassFile.ACC_PUBLIC,b->b.aload(0).aload(1).aload(2).aload(3).aload(4).aload(5).invokestatic(HOOK,"collect",mt("(L"+modelOwner+";"+where+parts+")V")).return_());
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
