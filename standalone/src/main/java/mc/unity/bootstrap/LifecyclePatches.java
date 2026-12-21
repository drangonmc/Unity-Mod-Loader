package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;
import java.util.function.*;
final class LifecyclePatches {
    private static final ClassDesc EVENTS = ClassDesc.of("mc.unity.core.Events");
    static void add(TransformPlan plan, boolean client) {
        ClientSurfacePatches.add(plan,client);
        TagPatches.add(plan,client);
        var config = ClassDesc.of("net.neoforged.fml.config.ConfigSync");
        var connection = ClassDesc.of("net.minecraft.network.Connection");
        plan.add("net/minecraft/network/Connection", TransformPlan.Stage.CONTENT, 12, "Play networking", "release connection receivers", (cf,model)->{
            int[] hits={0};
            var play=ClassDesc.of("mc.unity.core.PlayNetwork");
            var forget=MethodTypeDesc.of(ConstantDescs.CD_void,connection);
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("handleDisconnection") && m.methodType().equalsString("()V"),
                (code,element)->{
                    if(element instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/minecraft/network/PacketListener")
                            && call.name().equalsString("onDisconnect") && call.type().equalsString("(Lnet/minecraft/network/DisconnectionDetails;)V")){
                        hits[0]++;
                        var start=code.newLabel();var end=code.newLabel();var failed=code.newLabel();var done=code.newLabel();
                        code.labelBinding(start).with(element).labelBinding(end)
                            .aload(0).invokestatic(play,"forget",forget).goto_(done)
                            .labelBinding(failed).aload(0).invokestatic(play,"forget",forget).athrow()
                            .exceptionCatchAll(start,end,failed).labelBinding(done);
                    }else code.with(element);
                }));
            if(hits[0]!=1)throw new IOException("Changed 26.2 disconnection callback");
            return bytes;
        });
        String serverConfig = "net/minecraft/server/network/ServerConfigurationPacketListenerImpl";
        hook(plan,serverConfig,"startConfiguration","()V",b -> b.aload(0)
            .getfield(ClassDesc.ofInternalName(serverConfig),"connection",connection)
            .invokestatic(config,"initial",MethodTypeDesc.of(ConstantDescs.CD_void,connection)),null);
        plan.add("net/minecraft/world/entity/LivingEntity",TransformPlan.Stage.CONTENT, 10,"Unity entity equipment","collectEquipmentChanges",(cf,model)->{
            int[] hit={0};
            byte[] bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("collectEquipmentChanges") &&
                m.methodType().equalsString("(Ljava/util/Map;)Ljava/util/Map;"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals("java/util/Map") && call.name().equalsString("put") &&
                   call.type().equalsString("(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")){
                    hit[0]++;b.dup2().aload(0).aload(1).invokestatic(EVENTS,"equipmentChange",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/Map;)V"));
                }
                b.with(e);
            }));
            if(hit[0]!=1)throw new IOException("Unexpected 26.2 equipment change anchor count "+hit[0]);
            return bytes;
        });
        plan.add("net/minecraft/world/entity/ExperienceOrb",TransformPlan.Stage.CONTENT, 9,"Unity XP pickup","playerTouch",(cf,model)->{
            int[] count={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("playerTouch"),(b,e)->{
                if(e instanceof java.lang.classfile.instruction.FieldInstruction field && field.opcode()==Opcode.PUTFIELD && field.name().equalsString("takeXpDelay")){
                    count[0]++;var allow=b.newLabel();
                    b.aload(1).aload(0).invokestatic(EVENTS,"pickup",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/ExperienceOrb;)Z")).ifne(allow).pop2().return_().labelBinding(allow);
                }b.with(e);
            }));if(count[0]!=1)throw new IOException("Changed XP cooldown assignment");return bytes;
        });
        String entityArg="(Lnet/minecraft/world/entity/Entity;)V";
        String callbacks="net/minecraft/server/level/ServerLevel$EntityCallbacks";
        hook(plan,callbacks,"onTrackingStart",entityArg,null,b->b.aload(1).invokestatic(EVENTS,"loadedEntity",MethodTypeDesc.ofDescriptor(entityArg)));
        hook(plan,callbacks,"onTrackingEnd",entityArg,b->b.aload(1).invokestatic(EVENTS,"unloadingEntity",MethodTypeDesc.ofDescriptor(entityArg)),
            b->b.aload(1).invokestatic(EVENTS,"leftEntity",MethodTypeDesc.ofDescriptor(entityArg)));
        var playerTick=MethodTypeDesc.ofDescriptor("(Lnet/minecraft/world/entity/player/Player;)V");
        var neoTick=ClassDesc.of("mc.unity.adapter.neoforge.StorageGameplay");
        hook(plan,"net/minecraft/world/entity/player/Player","tick","()V",
             b->b.aload(0).dup().invokestatic(ClassDesc.of("net.minecraftforge.event.TickEvent$PlayerTickEvent$Pre"),"fire",playerTick).invokestatic(neoTick,"pre",playerTick),
             b->b.aload(0).dup().invokestatic(ClassDesc.of("net.minecraftforge.event.TickEvent$PlayerTickEvent$Post"),"fire",playerTick).invokestatic(neoTick,"post",playerTick));
        if (client) {
            hook(plan,"net/minecraft/client/multiplayer/ClientLevel$EntityCallbacks","onTrackingEnd",entityArg,null,b->b.aload(1).invokestatic(EVENTS,"leftEntity",MethodTypeDesc.ofDescriptor(entityArg)));
            clientLevels(plan);
            ClientRegistryPatches.add(plan);
            ClientInputPatches.add(plan);
            ForgeFramePatches.add(plan);
            String resourceManager="net/minecraft/server/packs/resources/ReloadableResourceManager";
            plan.add(resourceManager,TransformPlan.Stage.CONTENT, 8,"Unity client resources","reload callbacks",(cf,model)->{
                int[] hits={0};
                byte[] result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("createReload"),(b,e)->{
                    b.with(e);
                    if(e instanceof java.lang.classfile.instruction.FieldInstruction field && field.opcode()==Opcode.GETFIELD &&
                            field.owner().asInternalName().equals(resourceManager) && field.name().equalsString("listeners")){
                        hits[0]++;b.aload(0).getfield(ClassDesc.ofInternalName(resourceManager),"type",ClassDesc.of("net.minecraft.server.packs.PackType"))
                            .aload(0).invokestatic(ClassDesc.of("mc.unity.client.ClientData"),"reload",MethodTypeDesc.ofDescriptor("(Ljava/util/List;Lnet/minecraft/server/packs/PackType;Lnet/minecraft/server/packs/resources/ReloadableResourceManager;)Ljava/util/List;"));
                    }
                }));if(hits[0]!=1)throw new IOException("Changed client resource reload list");return result;
            });
            var connectionEvents=ClassDesc.of("mc.unity.client.ConnectionEvents");
            String playHandler="net/minecraft/client/multiplayer/ClientPacketListener";
            plan.add(playHandler,TransformPlan.Stage.CONTENT, 8,"Unity client play sessions","login",(cf,model)->{
                int[] hits={0,0,0};
                var result=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().equalsString("handleLogin") || m.methodName().equalsString("<init>"),(mb,element)->{
                    if(!(element instanceof CodeModel code)){mb.with(element);return;}
                    boolean login=code.parent().orElseThrow().methodName().equalsString("handleLogin");
                    mb.transformCode(code,(b,e)->{
                        if(e instanceof java.lang.classfile.instruction.ReturnInstruction){
                            hits[login?1:0]++;b.aload(0).invokestatic(connectionEvents,login?"ready":"init",MethodTypeDesc.ofDescriptor("(L"+playHandler+";)V"));
                        }
                        b.with(e);
                        if(login && e instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/minecraft/client/player/LocalPlayer") && call.name().equalsString("resetPos")){
                            hits[2]++;b.invokestatic(connectionEvents,"login",MethodTypeDesc.ofDescriptor("()V"));
                        }
                    });
                }));
                if(!java.util.Arrays.equals(hits,new int[]{1,1,1}))throw new IOException("Client play connection anchors "+java.util.Arrays.toString(hits));
                return result;
            });
            plan.add("net/minecraft/client/Minecraft",TransformPlan.Stage.CONTENT, 8,"Unity client play sessions","logout",(cf,model)->{
                int[] hits={0};
                var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("disconnect") && m.methodType().equalsString("(Lnet/minecraft/client/gui/screens/Screen;ZZ)V"),(b,e)->{
                    if(e instanceof java.lang.classfile.instruction.FieldInstruction field && field.opcode()==Opcode.PUTFIELD && field.name().equalsString("gameMode")){
                        hits[0]++;b.invokestatic(connectionEvents,"logout",MethodTypeDesc.ofDescriptor("()V"));
                    }
                    b.with(e);
                }));
                if(hits[0]!=1)throw new IOException("Client logout anchor count "+hits[0]);return result;
            });
            plan.add("net/minecraft/client/gui/Gui",TransformPlan.Stage.CONTENT, 8,"Forge screen rendering","screen extraction",(cf,model)->{
                int[] changes={0};
                String args="Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF";
                byte[] bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                    m -> m.methodName().equalsString("extractRenderState") &&
                         m.methodType().equalsString("(Lnet/minecraft/client/DeltaTracker;ZZ)V"),
                    CodeTransform.ofStateful(()->new CodeTransform(){
                    private Label draw, completed, failed;
                    public void atStart(CodeBuilder b) {
                        draw=b.newLabel();completed=b.newLabel();failed=b.newLabel();
                        // Register before the original crash reporter catches Throwable.
                        b.exceptionCatchAll(draw,completed,failed);
                    }
                    public void accept(CodeBuilder b,CodeElement e) {
                    if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals("net/minecraft/client/gui/screens/Screen") &&
                            i.name().equalsString("extractRenderStateWithTooltipAndSubtitles") && i.type().equalsString("("+args+")V")){
                        changes[0]++;
                        var bridge=ClassDesc.of("net.minecraftforge.client.event.ScreenEvent$Render");
                        String parameters="(Lnet/minecraft/client/gui/screens/Screen;"+args+"F)";
                        int screen=b.allocateLocal(TypeKind.REFERENCE),graphics=b.allocateLocal(TypeKind.REFERENCE);
                        int x=b.allocateLocal(TypeKind.INT),y=b.allocateLocal(TypeKind.INT),tick=b.allocateLocal(TypeKind.FLOAT),eventTick=b.allocateLocal(TypeKind.FLOAT),active=b.allocateLocal(TypeKind.INT);
                        var cancelled=b.newLabel();var rethrow=b.newLabel();var finish=b.newLabel();var done=b.newLabel();
                        b.fstore(tick).istore(y).istore(x).astore(graphics).astore(screen);
                        b.aload(0).aload(graphics).fload(tick).invokevirtual(ClassDesc.of("net.minecraft.client.gui.Gui"),
                            "unityDrawLowerLayers",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V"));
                        b.invokestatic(bridge,"listening",MethodTypeDesc.ofDescriptor("()Z"),true).istore(active).fload(tick).fstore(eventTick).iload(active).ifeq(draw);
                        b.invokestatic(bridge,"partialTick",MethodTypeDesc.ofDescriptor("()F"),true).fstore(eventTick);
                        b.aload(screen).aload(graphics).iload(x).iload(y).fload(eventTick).fload(tick).invokestatic(bridge,"before",MethodTypeDesc.ofDescriptor(parameters+"Z"),true).ifne(cancelled);
                        // Preserve the actual vanilla invocation so Fabric Screen API and author Mixins can still target it.
                        b.labelBinding(draw).aload(screen).aload(graphics).iload(x).iload(y).fload(tick).with(e).labelBinding(completed).goto_(finish);
                        b.labelBinding(failed).iload(active).ifeq(rethrow).aload(graphics).invokestatic(bridge,"abort",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"),true);
                        b.labelBinding(rethrow).athrow();
                        b.labelBinding(cancelled).aload(graphics).invokestatic(bridge,"abort",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"),true).goto_(done);
                        b.labelBinding(finish).iload(active).ifeq(done).aload(screen).aload(graphics).iload(x).iload(y).fload(eventTick).fload(tick)
                         .invokestatic(bridge,"after",MethodTypeDesc.ofDescriptor(parameters+"V"),true).labelBinding(done);
                    }else b.with(e);
                    }
                })));
                if(changes[0]!=1)throw new IOException("Unexpected screen render anchor count "+changes[0]);
                return bytes;
            });
            plan.add("net/minecraft/client/KeyboardHandler",TransformPlan.Stage.CONTENT, 8,"Forge key input","keyPress",(cf,model)->{
                int[] changed={0};
                var output=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().equalsString("keyPress") &&
                        m.methodType().equalsString("(JILnet/minecraft/client/input/KeyEvent;)V"),(builder,element)->{
                    if(!(element instanceof CodeModel code)){builder.with(element);return;}
                    long returns=code.elementStream().filter(e->e instanceof java.lang.classfile.instruction.ReturnInstruction).count();
                    if(returns!=6)throw new IllegalStateException("Unexpected 26.2 keyboard return paths: "+returns);
                    int[] index={0};
                    builder.transformCode(code,(b,e)->{
                        if(e instanceof java.lang.classfile.instruction.ReturnInstruction && ++index[0]==returns){
                            changed[0]++;b.aload(4).iload(3).invokestatic(ClassDesc.of("net.minecraftforge.client.event.InputEvent$Key"),"dispatch",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/input/KeyEvent;I)V"));
                        }
                        b.with(e);
                    });
                }));
                if(changed[0]!=1)throw new IOException("Missing client input dispatch point");
                return output;
            });
            String configuration="net/minecraft/client/multiplayer/ClientConfigurationPacketListenerImpl";
            var payload=ClassDesc.of("net.minecraft.network.protocol.common.custom.CustomPacketPayload");
            hook(plan,configuration,"handleCustomPayload","("+payload.descriptorString()+")V",b -> {
                var original=b.newLabel();
                b.aload(1).aload(0).getfield(ClassDesc.ofInternalName(configuration),"connection",connection)
                 .invokestatic(config,"receive",MethodTypeDesc.of(ConstantDescs.CD_boolean,payload,connection))
                 .ifeq(original).return_().labelBinding(original);
            },null);
            for (String listener:java.util.List.of(configuration,"net/minecraft/client/multiplayer/ClientPacketListener")) {
                boolean play=listener.endsWith("/ClientPacketListener");
                hook(plan,listener,play?"close":"onDisconnect",play?"()V":"(Lnet/minecraft/network/DisconnectionDetails;)V",
                    b->{
                        b.aload(0).getfield(ClassDesc.ofInternalName(listener),"connection",connection)
                            .invokestatic(config,"disconnected",MethodTypeDesc.of(ConstantDescs.CD_void,connection));
                        if(play)b.invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.DataMaps"),"clearClient",MethodTypeDesc.of(ConstantDescs.CD_void));
                    },null);
            }
            String target = "net/minecraft/client/Minecraft";
            plan.add(target, TransformPlan.Stage.CONTENT, 7, "Unity client setup", "<init> first resource reload", (cf, m) -> {
                int[] hits = {0, 0};
                var bytes = cf.transformClass(m,
                    ClassTransform.transformingMethodBodies(
                        method -> method.methodName().equalsString("<init>"), (b, e) -> {
                            if (e instanceof java.lang.classfile.instruction.NewObjectInstruction alloc
                                && alloc.className().asInternalName().equals("net/minecraft/client/Options")) {
                                b.invokestatic(EVENTS, "clientBeforeOptions", MethodTypeDesc.of(ConstantDescs.CD_void));
                                hits[1]++;
                            }
                            if (e instanceof InvokeInstruction i && i.name().equalsString("createReload")
                                && i.owner().asInternalName().equals(
                                    "net/minecraft/server/packs/resources/ReloadableResourceManager")) {
                                hits[0]++;
                                b.invokestatic(ClassDesc.of("mc.unity.runtime.ClientHooks"), "resourceSetupPending",
                                    MethodTypeDesc.of(ConstantDescs.CD_void));
                            }
                            b.with(e);
                        }));
                if (hits[0] != 1 || hits[1] != 1)
                    throw new IOException("Missing first client resource reload");
                return bytes;
            });
            plan.add("net/minecraft/server/packs/resources/ReloadableResourceManager",TransformPlan.Stage.CONTENT, 8,"Unity client setup","mounted client resource packs",(cf,m)->{
                int[] hits={0};
                var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("createReload"),(builder,el)->{
                    builder.with(el);
                    if(el instanceof java.lang.classfile.instruction.FieldInstruction field && field.opcode()==Opcode.PUTFIELD &&
                            field.name().equalsString("resources") && field.owner().asInternalName().equals("net/minecraft/server/packs/resources/ReloadableResourceManager")){
                        hits[0]++;builder.invokestatic(ClassDesc.of("mc.unity.runtime.ClientHooks"),"resourcesMounted",MethodTypeDesc.of(ConstantDescs.CD_void));
                    }
                }));
                if(hits[0]!=1)throw new IOException("Client resource pack mounting changed");
                return bytes;
            });
            var clientEvents=ClassDesc.of("mc.unity.client.ClientEvents");
            hook(plan,target,"run","()V",b->b.aload(0).invokestatic(clientEvents,"started",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/Minecraft;)V")),null);
            hook(plan,target,"close","()V",b->b.aload(0).invokestatic(clientEvents,"stopping",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/Minecraft;)V")),null);
            var levelArg=MethodTypeDesc.ofDescriptor("(Lnet/minecraft/client/multiplayer/ClientLevel;)V");
            hook(plan,"net/minecraft/client/multiplayer/ClientLevel","tick","(Ljava/util/function/BooleanSupplier;)V",
                b->b.aload(0).invokestatic(clientEvents,"levelStart",levelArg), b->b.aload(0).invokestatic(clientEvents,"levelEnd",levelArg));
            hook(plan, target, "tick", "()V",
                b -> call(b, "clientPre", "()V"), b -> call(b, "clientPost", "()V"));
        }
        {
            String serverTarget=client?"net/minecraft/client/server/IntegratedServer":"net/minecraft/server/dedicated/DedicatedServer";
            plan.add(serverTarget, TransformPlan.Stage.CONTENT, 7, "Unity lifecycle", "initServer()Z",
                (cf, m) -> {
                    int[] hits = {0, 0};
                    var bytes = cf.transformClass(m,
                        ClassTransform.transformingMethodBodies(method
                            -> method.methodName().equalsString("initServer")
                                && method.methodType().equalsString("()Z"),
                            (b, e) -> {
                                if (e instanceof InvokeInstruction invoke
                                    && invoke.name().equalsString("loadLevel")) {
                                    hits[0]++;
                                    b.aload(0).invokestatic(ClassDesc.of("mc.unity.runtime.ServerHooks"),"about",MethodTypeDesc.ofDescriptor("(Lnet/minecraft/server/MinecraftServer;)V"));
                                }
                                if (e instanceof Instruction i && i.opcode() == Opcode.IRETURN) {
                                    hits[1]++;
                                    var skip = b.newLabel();
                                    b.dup().ifeq(skip);
                                    call(b.aload(0), "starting", "(Lnet/minecraft/server/MinecraftServer;)V");
                                    b.labelBinding(skip);
                                }
                                b.with(e);
                            }));
                    if (hits[0] != 1 || hits[1] == 0)
                        throw new IOException("Missing DedicatedServer startup anchor");
                    return bytes;
                });
            String player = "Lnet/minecraft/server/level/ServerPlayer;",
                   list = "net/minecraft/server/players/PlayerList";
            hook(plan, list, "placeNewPlayer",
                "(Lnet/minecraft/network/Connection;" + player
                    + "Lnet/minecraft/server/network/CommonListenerCookie;)V",
                null, b -> call(b.aload(2), "joined", "(" + player + ")V"));
            hook(plan, list, "remove", "(" + player + ")V",
                b -> call(b.aload(1), "left", "(" + player + ")V"), null);
            String args = "(Lnet/minecraft/server/MinecraftServer;Ljava/util/function/BooleanSupplier;)V";
            hook(plan, "net/minecraft/server/MinecraftServer", "tickServer",
                "(Ljava/util/function/BooleanSupplier;)V",
                b
                -> call(b.aload(0).aload(1), "tickPre", args),
                b -> call(b.aload(0).aload(1), "tickPost", args));
        }
    }
    private static void call(CodeBuilder b, String method, String desc) {
        b.invokestatic(EVENTS, method, MethodTypeDesc.ofDescriptor(desc));
    }
    private static void hook(TransformPlan plan, String target, String method, String desc,
        Consumer<CodeBuilder> start, Consumer<CodeBuilder> end) {
        plan.add(target, TransformPlan.Stage.CONTENT, 10, "Unity events", method + desc, (cf, m) -> {
            boolean[] entered = {false}, returned = {false};
            var bytes = cf.transformClass(m,
                ClassTransform.transformingMethodBodies(
                    x -> x.methodName().equalsString(method) && x.methodType().equalsString(desc), (b, e) -> {
                        if (e instanceof Instruction i) {
                            if (!entered[0]) {
                                entered[0] = true;
                                if (start != null)
                                    start.accept(b);
                            }
                            if (i.opcode() == Opcode.RETURN) {
                                returned[0] = true;
                                if (end != null)
                                    end.accept(b);
                            }
                        }
                        b.with(e);
                    }));
            if (!entered[0] || !returned[0])
                throw new IOException("Missing event anchor " + method);
            return bytes;
        });
    }
    private static void clientLevels(TransformPlan plan){
        String mc="net/minecraft/client/Minecraft";
        var type=ClassDesc.of("net.minecraft.client.multiplayer.ClientLevel");
        var level=ClassDesc.of("net.minecraft.world.level.Level");
        var signature=MethodTypeDesc.of(ConstantDescs.CD_void,level,level);
        for(String name:java.util.List.of("setLevel","disconnect","clearClientLevel")){
            plan.add(mc,TransformPlan.Stage.CONTENT, 8,"Unity client world lifecycle",name,(cf,model)->{
                int[] hits={0};
                byte[] bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(name),(b,e)->{
                    if(e instanceof java.lang.classfile.instruction.FieldInstruction field && field.opcode()==Opcode.PUTFIELD &&
                            field.owner().asInternalName().equals(mc) && field.name().equalsString("level") && field.typeSymbol().equals(type)){
                        int next=b.allocateLocal(TypeKind.REFERENCE), previous=b.allocateLocal(TypeKind.REFERENCE);
                        b.astore(next).dup().getfield(ClassDesc.ofInternalName(mc),"level",type).astore(previous);
                        b.aload(previous).aload(next).invokestatic(EVENTS,"beforeClientLevel",signature);
                        b.aload(next).with(e);
                        b.aload(previous).aload(next).invokestatic(EVENTS,"afterClientLevel",signature);
                        hits[0]++;
                    }else b.with(e);
                }));
                if(hits[0]!=1)throw new IOException("Unexpected Minecraft client world assignment count in "+name+": "+hits[0]);
                return bytes;
            });
        }
    }

}
