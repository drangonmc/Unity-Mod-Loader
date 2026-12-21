package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;
import static java.lang.classfile.ClassFile.ACC_PUBLIC;
import static java.lang.classfile.ClassFile.ACC_PRIVATE;
final class StoragePatches {
    private static MethodTypeDesc mt(String s){return MethodTypeDesc.ofDescriptor(s);}
    static void add(TransformPlan plan,boolean client) {
        String players="net/minecraft/server/players/PlayerList", player="Lnet/minecraft/server/level/ServerPlayer;";
        var sync=ClassDesc.of("mc.unity.adapter.neoforge.RecipeSync");var event=ClassDesc.of("net.neoforged.neoforge.event.OnDatapackSyncEvent");
        for(String method:java.util.List.of("placeNewPlayer","reloadResources")){
            boolean login=method.equals("placeNewPlayer");
            plan.add(players,TransformPlan.Stage.EXTENSIONS, 27,"NeoForge data sync",method,(cf,m)->{
                int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString(method),
                    CodeTransform.ofStateful(()->new CodeTransform(){
                        int slot;
                        public void atStart(CodeBuilder b){slot=b.allocateLocal(TypeKind.REFERENCE);b.aconst_null().astore(slot);}
                        public void accept(CodeBuilder b,CodeElement e){
                            if(e instanceof InvokeInstruction call && call.name().equalsString("getRecipeManager")){
                                hits[0]++;b.aload(0);if(login)b.aload(2);else b.aconst_null();
                                b.invokestatic(sync,"event",mt("(L"+players+";"+player+")"+event.descriptorString())).astore(slot);
                            }
                            if(e instanceof ReturnInstruction)b.aload(slot).invokestatic(sync,"send",MethodTypeDesc.of(CD_void,event));
                            b.with(e);
                        }
                    })));if(hits[0]!=1)throw new IllegalStateException("Changed data sync anchor "+method);return bytes;
            });
        }
        InventoryRoutePatches.add(plan);
        var hooks=ClassDesc.of("mc.unity.adapter.neoforge.CapabilityChanges");
        // The platform declares this override on the chest itself, not only on BlockEntity.
        plan.add("net/minecraft/world/level/block/entity/ChestBlockEntity",TransformPlan.Stage.EXTENSIONS,26,
            "Container capabilities","setBlockState",(cf,model)->{
                var owner=model.thisClass().asSymbol();
                var parent=model.superclass().orElseThrow().asSymbol();
                var blockState=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
                var setter=MethodTypeDesc.of(CD_void,blockState);
                if(model.methods().stream().anyMatch(m->m.methodName().equalsString("setBlockState") && m.methodTypeSymbol().equals(setter)))
                    throw new java.io.IOException("Chest block state setter is already declared");
                return cf.transformClass(model,ClassTransform.endHandler(c->c.withMethodBody("setBlockState",setter,ACC_PUBLIC,
                    code->code.aload(0).invokevirtual(owner,"getBlockState",MethodTypeDesc.of(blockState)).astore(2)
                        .aload(0).aload(1).invokespecial(parent,"setBlockState",setter)
                        .aload(0).aload(2).aload(1).invokestatic(hooks,"chestChanged",MethodTypeDesc.of(CD_void,owner,blockState,blockState))
                        .return_())));
            });
        String chunk="net/minecraft/world/level/chunk/LevelChunk",pos="Lnet/minecraft/core/BlockPos;";
        plan.add(chunk,TransformPlan.Stage.EXTENSIONS, 16,"NeoForge capabilities","replace or remove block entity",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(method->true,(builder,element)->{
                if(!(element instanceof CodeModel body)){builder.with(element);return;}
                var name=body.parent().orElseThrow().methodName().stringValue();
                if(!name.equals("setBlockEntity") && !name.equals("removeBlockEntity")){builder.with(body);return;}
                builder.transformCode(body,(b,e)->{
                    b.with(e);
                    if(!(e instanceof InvokeInstruction call) || !call.owner().asInternalName().equals("java/util/Map"))return;
                    if(name.equals("setBlockEntity") && call.name().equalsString("put")){
                        hits[0]++;var same=b.newLabel();
                        b.dup().aload(1).if_acmpeq(same).aload(0).aload(1).invokevirtual(ClassDesc.of("net.minecraft.world.level.block.entity.BlockEntity"),"getBlockPos",mt("()"+pos))
                            .invokestatic(hooks,"changed",mt("(L"+chunk+";"+pos+")V")).labelBinding(same);
                    } else if(name.equals("removeBlockEntity") && call.name().equalsString("remove")){
                        hits[1]++;var absent=b.newLabel();b.dup().ifnull(absent).aload(0).aload(1)
                            .invokestatic(hooks,"changed",mt("(L"+chunk+";"+pos+")V")).labelBinding(absent);
                    }
                });
            }));if(!java.util.Arrays.equals(hits,new int[]{1,1}))throw new IllegalStateException("Changed block entity map anchors "+java.util.Arrays.toString(hits));return bytes;
        });
        plan.add(chunk,TransformPlan.Stage.EXTENSIONS, 15,"NeoForge capabilities","changed block", (cf,model)->cf.transformClass(model,
            ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("setBlockState"),(b,e)->{
                if(e instanceof ReturnInstruction){var skip=b.newLabel();b.dup().ifnull(skip).aload(0).aload(1).invokestatic(hooks,"changed",mt("(L"+chunk+";"+pos+")V")).labelBinding(skip);}
                b.with(e);
            })));
        String level="net/minecraft/world/level/Level",tileName="net/minecraft/world/level/block/entity/BlockEntity";
        var tiles=ClassDesc.of("mc.unity.adapter.neoforge.StorageTiles");
        var tileType=ClassDesc.ofInternalName(tileName);var levelType=ClassDesc.ofInternalName(level);var set=ClassDesc.of("java.util.Set");
        plan.add(tileName,TransformPlan.Stage.EXTENSIONS, 23,"NeoForge tiles","lifecycle methods",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->{
            var interfaces=new java.util.ArrayList<ClassDesc>();m.interfaces().forEach(it->interfaces.add(it.asSymbol()));
            interfaces.add(ClassDesc.of("mc.unity.adapter.neoforge.StorageTiles$Lifecycle"));c.withInterfaceSymbols(interfaces);
        })));
        plan.add(level,TransformPlan.Stage.EXTENSIONS, 23,"NeoForge tiles","per-world pending loads",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->{
            var interfaces=new java.util.ArrayList<ClassDesc>();m.interfaces().forEach(it->interfaces.add(it.asSymbol()));
            interfaces.add(ClassDesc.of("mc.unity.adapter.neoforge.StorageTiles$Pending"));c.withInterfaceSymbols(interfaces);
            LazyHolder.add(c,levelType,"unityPendingTiles",set,ClassDesc.of("java.util.LinkedHashSet"),false);
        })));
        plan.add(level,TransformPlan.Stage.EXTENSIONS, 24,"NeoForge tiles","deliver loads before ticking",(cf,m)->cf.transformClass(m,
            ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("tickBlockEntities"),CodeTransform.ofStateful(()->new CodeTransform(){
                public void atStart(CodeBuilder b){b.aload(0).invokestatic(tiles,"tick",MethodTypeDesc.of(CD_void,levelType));}
                public void accept(CodeBuilder b,CodeElement e){b.with(e);}
            }))));
        plan.add(chunk,TransformPlan.Stage.EXTENSIONS, 24,"NeoForge tiles","queue attached tiles",(cf,m)->{
            int[] hits={0,0,0};var bytes=cf.transformClass(m,ClassTransform.transformingMethods(method->true,(builder,el)->{
                if(!(el instanceof CodeModel body)){builder.with(el);return;}
                String name=body.parent().orElseThrow().methodName().stringValue();
                builder.transformCode(body,new CodeTransform(){
                    public void atStart(CodeBuilder b){
                        if(name.equals("registerAllBlockEntitiesAfterLevelLoad")){hits[1]++;b.aload(0).invokestatic(tiles,"loaded",mt("(L"+chunk+";)V"));}
                        if(name.equals("clearAllBlockEntities")){hits[2]++;b.aload(0).invokestatic(tiles,"unloaded",mt("(L"+chunk+";)V"));}
                    }
                    public void accept(CodeBuilder b,CodeElement e){
                        b.with(e);
                        if(name.equals("addAndRegisterBlockEntity") && e instanceof InvokeInstruction call && call.name().equalsString("updateBlockEntityTicker")){
                            hits[0]++;b.aload(1).invokestatic(tiles,"added",MethodTypeDesc.of(CD_void,tileType));
                        }
                    }
                });
            })); if(!java.util.Arrays.equals(hits,new int[]{1,1,1}))throw new IllegalStateException("Changed block entity lifecycle anchors "+java.util.Arrays.toString(hits));return bytes;
        });
        var friendly=ClassDesc.of("net.minecraft.network.FriendlyByteBuf");
        plan.add("net/minecraft/network/FriendlyByteBuf",TransformPlan.Stage.EXTENSIONS, 15,"NeoForge networking","narrow byte write",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(c->
            c.withMethodBody("writeByte",MethodTypeDesc.of(friendly,CD_byte),ACC_PUBLIC,b->b.aload(0).iload(1).invokevirtual(friendly,"writeByte",MethodTypeDesc.of(friendly,CD_int)).areturn()))));
        String network="net/minecraft/network/";
        String serializers=network+"syncher/EntityDataSerializers";
        var serializer=ClassDesc.ofInternalName(network+"syncher/EntityDataSerializer");
        var table=ClassDesc.of("net.minecraft.util.CrudeIncrementalIntIdentityHashBiMap");
        var serializerHooks=ClassDesc.of("net.neoforged.neoforge.common.CommonHooks");
        Gameplay72Patches.call(plan,serializers,"getSerializer","net/minecraft/util/CrudeIncrementalIntIdentityHashBiMap",
            "byId",1,(c,i)->c.swap().invokestatic(serializerHooks,"getSerializer",MethodTypeDesc.of(serializer,CD_int,table)));
        Gameplay72Patches.call(plan,serializers,"getSerializedId","net/minecraft/util/CrudeIncrementalIntIdentityHashBiMap",
            "getId",1,(c,i)->c.swap().invokestatic(serializerHooks,"getSerializerId",MethodTypeDesc.of(CD_int,serializer,table)));
        var conn=ClassDesc.ofInternalName(network+"Connection");
        var flow=ClassDesc.ofInternalName(network+"protocol/PacketFlow");
        var protocol=ClassDesc.ofInternalName(network+"ProtocolInfo");
        plan.add(network+"Connection",TransformPlan.Stage.EXTENSIONS,17,"NeoForge connection","active protocol",(cf,m)->
            cf.transformClass(m,ClassTransform.endHandler(c->{
                c.withField("unityInboundProtocol",protocol,ACC_PRIVATE|ClassFile.ACC_VOLATILE);
                c.withMethodBody("getDirection",MethodTypeDesc.of(flow),ACC_PUBLIC,b->b.aload(0).getfield(conn,"receiving",flow).areturn());
                c.withMethodBody("getInboundProtocol",MethodTypeDesc.of(protocol),ACC_PUBLIC,b->b.aload(0)
                    .getfield(conn,"unityInboundProtocol",protocol).ldc("Inbound protocol not set")
                    .invokestatic(ClassDesc.of("java.util.Objects"),"requireNonNull",MethodTypeDesc.of(CD_Object,CD_Object,CD_String))
                    .checkcast(protocol).areturn());
            })));
        Gameplay72Patches.call(plan,network+"Connection","setupInboundProtocol",network+"UnconfiguredPipelineHandler",
            "setupInboundProtocol",1,(c,i)->c.aload(0).aload(1).putfield(conn,"unityInboundProtocol",protocol).with(i));
        var buf=ClassDesc.of("net.minecraft.network.RegistryFriendlyByteBuf");
        String args="(Lio/netty/buffer/ByteBuf;Lnet/minecraft/core/RegistryAccess;";
        plan.add("net/minecraft/network/RegistryFriendlyByteBuf",TransformPlan.Stage.EXTENSIONS, 15,"NeoForge networking","connection-aware buffer",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->{
            var type=ClassDesc.of("net.neoforged.neoforge.network.connection.ConnectionType");
            var interfaces=new java.util.ArrayList<ClassDesc>();
            model.interfaces().forEach(i->interfaces.add(i.asSymbol()));
            interfaces.add(ClassDesc.of("mc.unity.core.PayloadBuffers$Decorated"));
            c.withInterfaceSymbols(interfaces);
            var function=ClassDesc.of("java.util.function.Function");
            c.withField("unityDecorator",function,ACC_PRIVATE);
            c.withMethodBody("unityDecorator",MethodTypeDesc.of(function),ACC_PUBLIC,b->
                b.aload(0).getfield(buf,"unityDecorator",function).areturn());
            c.withMethodBody("unityDecorator",MethodTypeDesc.of(CD_void,function),ACC_PUBLIC,b->
                b.aload(0).aload(1).putfield(buf,"unityDecorator",function).return_());
            c.withField("unityConnectionType",type,ACC_PRIVATE);
            var access=ClassDesc.of("net.minecraft.core.RegistryAccess");
            var raw=ClassDesc.of("io.netty.buffer.ByteBuf");
            var create=MethodTypeDesc.of(buf,access,type,raw);
            var factory=MethodTypeDesc.of(ClassDesc.of("java.util.function.Function"),access,type);
            c.withMethodBody("unityWrapBuffer",create,ACC_PRIVATE|ClassFile.ACC_STATIC|ClassFile.ACC_SYNTHETIC,b->
                b.new_(buf).dup().aload(2).aload(0).aload(1).invokespecial(buf,"<init>",MethodTypeDesc.of(CD_void,raw,access,type)).areturn());
            var metafactory=MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC,ClassDesc.of("java.lang.invoke.LambdaMetafactory"),
                "metafactory",mt("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;"));
            var target=MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC,buf,"unityWrapBuffer",create);
            var apply=DynamicCallSiteDesc.of(metafactory,"apply",factory,MethodTypeDesc.of(CD_Object,CD_Object),target,MethodTypeDesc.of(buf,raw));
            c.withMethodBody("decorator",factory,ACC_PUBLIC|ClassFile.ACC_STATIC,b->b.aload(0).aload(1).invokedynamic(apply).areturn());

            c.withMethodBody("<init>",mt(args+type.descriptorString()+")V"),ACC_PUBLIC,b->b.aload(0).aload(1).aload(2).invokespecial(buf,"<init>",mt(args+")V")).aload(0).aload(3).putfield(buf,"unityConnectionType",type).return_());
            c.withMethodBody("getConnectionType",MethodTypeDesc.of(type),ACC_PUBLIC,b->{var populated=b.newLabel();b.aload(0).getfield(buf,"unityConnectionType",type).dup().ifnonnull(populated).pop().getstatic(type,"OTHER",type).labelBinding(populated).areturn();});
        })));
        // A Unity handshake is not a native NeoForge handshake. Keep OTHER on both directions
        // unless a caller explicitly supplies a different ConnectionType to the public decorator.
        var peer=ClassDesc.of("net.neoforged.neoforge.network.connection.ConnectionType");
        String registryBuffer="net/minecraft/network/RegistryFriendlyByteBuf";
        var decorators=ClassDesc.of("mc.unity.core.PayloadBuffers");
        String factoryType="Ljava/util/function/Function;",registryType="Lnet/minecraft/core/RegistryAccess;";
        Gameplay72Patches.entry(plan,registryBuffer,"decorator","("+registryType+")"+factoryType,c->{
            var ordinary=c.newLabel();
            c.aload(0).invokestatic(decorators,"current",mt("("+registryType+")"+factoryType))
                .dup().ifnull(ordinary).areturn().labelBinding(ordinary).pop();
        });
        java.util.function.BiConsumer<CodeBuilder,InvokeInstruction> decorate=(c,i)->{
            var begin=c.newLabel();var done=c.newLabel();var failed=c.newLabel();var next=c.newLabel();
            c.dup().dup().getstatic(peer,"OTHER",peer).invokestatic(buf,"decorator",i.typeSymbol().insertParameterTypes(1,peer))
                .invokestatic(decorators,"begin",mt("("+registryType+factoryType+")V"))
                .labelBinding(begin).with(i).labelBinding(done).invokestatic(decorators,"end",mt("()V"))
                .invokestatic(decorators,"remember",mt("("+factoryType+")"+factoryType)).goto_(next)
                .labelBinding(failed).invokestatic(decorators,"end",mt("()V")).athrow()
                .labelBinding(next).exceptionCatchAll(begin,done,failed);
        };
        Gameplay72Patches.call(plan,players,"placeNewPlayer",registryBuffer,"decorator",1,decorate);
        Gameplay72Patches.call(plan,"net/minecraft/server/network/ServerConfigurationPacketListenerImpl",
            "handleConfigurationFinished",registryBuffer,"decorator",1,decorate);
        if(client)Gameplay72Patches.call(plan,"net/minecraft/client/multiplayer/ClientConfigurationPacketListenerImpl",
            "handleConfigurationFinished",registryBuffer,"decorator",2,decorate);
        if(!client) {
            // Common block entities can invalidate model data on both sides. Dedicated servers have no renderer.
            plan.add(tileName,TransformPlan.Stage.EXTENSIONS, 20,"NeoForge models","dedicated model invalidation",(cf,model)->cf.transformClass(model,
                ClassTransform.endHandler(c->c.withMethodBody("requestModelDataUpdate",mt("()V"),ACC_PUBLIC,b->b.return_()))));
        }
        if(client) {
            String screen="net/minecraft/client/gui/screens/inventory/AbstractContainerScreen";
            plan.add(screen,TransformPlan.Stage.EXTENSIONS, 21,"NeoForge menus","layout accessors",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
                for(var pair:java.util.Map.of("getGuiLeft","leftPos","getGuiTop","topPos","getXSize","imageWidth","getYSize","imageHeight").entrySet())
                    b.withMethodBody(pair.getKey(),mt("()I"),ACC_PUBLIC,code->code.aload(0).getfield(ClassDesc.ofInternalName(screen),pair.getValue(),CD_int).ireturn());
            })));
            String lighting="net/minecraft/client/renderer/block/ModelBlockRenderer";
            plan.add(lighting,TransformPlan.Stage.EXTENSIONS, 21,"NeoForge colors","block extension tints",(cf,m)->{
                var owner=ClassDesc.ofInternalName(lighting); var list=ClassDesc.of("java.util.List");var colors=ClassDesc.of("it.unimi.dsi.fastutil.ints.IntList");
                int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("computeTintColor"),(b,e)->{
                    b.with(e);
                    if(e instanceof FieldInstruction field && field.opcode()==Opcode.PUTFIELD && field.name().equalsString("tintSourcesInitialized")){
                        hits[0]++;b.aload(0).getfield(owner,"tintSources",list).aload(0).getfield(owner,"computedTintValues",colors)
                            .aload(1).aload(2).aload(3).invokestatic(ClassDesc.of("mc.unity.client.StorageClient"),"tints",
                            mt("(Ljava/util/List;Lit/unimi/dsi/fastutil/ints/IntList;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;"+pos+")V"));
                    }
                }));if(hits[0]!=1)throw new IllegalStateException("Changed dynamic tint initialization");return bytes;
            });
            String bakery="net/minecraft/client/resources/model/ModelBakery", future="Ljava/util/concurrent/CompletableFuture;";
            plan.add(bakery,TransformPlan.Stage.EXTENSIONS, 22,"NeoForge models","mutable bake results",(cf,model)->cf.transformClass(model,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("bakeModels"),(b,e)->{
                    if(e instanceof ReturnInstruction)b.aload(0).aload(1).invokestatic(ClassDesc.of("mc.unity.client.StorageClient"),"baked",mt("("+future+"L"+bakery+";Lnet/minecraft/client/resources/model/sprite/MaterialBaker;)"+future));
                    b.with(e);
                })));
            var modelData=ClassDesc.of("net.neoforged.neoforge.model.data.ModelData");var tile=ClassDesc.of("net.minecraft.world.level.block.entity.BlockEntity");
            plan.add("net/minecraft/world/level/block/entity/BlockEntity",TransformPlan.Stage.EXTENSIONS, 20,"NeoForge models","block entity rendering data",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->{
                c.withMethodBody("getModelData",MethodTypeDesc.of(modelData),ACC_PUBLIC,b->b.getstatic(modelData,"EMPTY",modelData).areturn());
                c.withMethodBody("requestModelDataUpdate",mt("()V"),ACC_PUBLIC,b->b.aload(0).invokestatic(ClassDesc.of("net.minecraftforge.client.model.data.ModelDataManager"),"refresh",MethodTypeDesc.of(CD_void,tile)).return_());
            })));
            plan.add("net/minecraft/client/renderer/block/BlockAndTintGetter",TransformPlan.Stage.EXTENSIONS, 20,"NeoForge models","position data",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->
                c.withMethodBody("getModelData",mt("("+pos+")"+modelData.descriptorString()),ACC_PUBLIC,b->{
                    b.aload(0).aload(1).invokestatic(ClassDesc.of("net.minecraftforge.client.model.data.ModelDataManager"),
                        "neoData",mt("(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;"+pos+")"+modelData.descriptorString())).areturn();
                }))));
        }
        var entity=ClassDesc.of("net.minecraft.world.entity.Entity");var cap=ClassDesc.of("net.neoforged.neoforge.capabilities.EntityCapability");
        plan.add("net/minecraft/world/entity/Entity",TransformPlan.Stage.EXTENSIONS, 16,"NeoForge capabilities","entity lookup",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->{
            if(model.methods().stream().noneMatch(m->m.methodName().equalsString("getCapability") && m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_Object,cap))))
                c.withMethodBody("getCapability",MethodTypeDesc.of(CD_Object,cap),ACC_PUBLIC,b->b.aload(1).aload(0).aconst_null().invokevirtual(cap,"getCapability",MethodTypeDesc.of(CD_Object,entity,CD_Object)).areturn());
            c.withMethodBody("getCapability",MethodTypeDesc.of(CD_Object,cap,CD_Object),ACC_PUBLIC,b->b.aload(1).aload(0).aload(2)
                .invokevirtual(cap,"getCapability",MethodTypeDesc.of(CD_Object,entity,CD_Object)).areturn());
        })));
        plan.add("net/minecraft/world/item/ItemStack",TransformPlan.Stage.EXTENSIONS, 19,"NeoForge tooltips","after native tooltip details",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("getTooltipLines"),
                CodeTransform.ofStateful(()->new CodeTransform(){
                    boolean details;
                    public void accept(CodeBuilder b,CodeElement e){
                        if(e instanceof InvokeInstruction call && call.name().equalsString("addDetailsToTooltip"))details=true;
                        if(details && e instanceof ReturnInstruction) {
                            hits[0]++;b.aload(0).aload(1).aload(2).aload(3).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.StorageGameplay"),"tooltip",
                                mt("(Ljava/util/List;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/TooltipFlag;)Ljava/util/List;"));
                            details=false;
                        }
                        b.with(e);
                    }
                })));if(hits[0]!=1)throw new IllegalStateException("Changed item tooltip anchor");return bytes;
        });
        var stack=ClassDesc.of("net.minecraft.world.item.ItemStack");var ability=ClassDesc.of("net.neoforged.neoforge.common.ItemAbility");
        plan.add("net/minecraft/world/item/ItemStack",TransformPlan.Stage.EXTENSIONS, 16,"Unity tool actions","native item abilities",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->{
            for(var action: java.util.List.of(ability,ClassDesc.of("net.minecraftforge.common.ToolAction"))) {
                var sig=MethodTypeDesc.of(CD_boolean,action);
                var item=ClassDesc.of("net.minecraft.world.item.Item");
                c.withMethodBody("canPerformAction",sig,ACC_PUBLIC,b->b.aload(0).invokevirtual(stack,"getItem",MethodTypeDesc.of(item))
                    .aload(0).aload(1).invokevirtual(item,"canPerformAction",MethodTypeDesc.of(CD_boolean,action.equals(ability)?ClassDesc.of("net.minecraft.world.item.ItemInstance"):stack,action)).ireturn());
            }
        })));
    }
}
