package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.function.BiConsumer;

final class ForgeFramePatches {
    private static final String C="net/minecraft/client/", CHAT="Lnet/minecraft/network/chat/Component;",BOUND="Lnet/minecraft/network/chat/ChatType$Bound;",SIGNED="Lnet/minecraft/network/chat/PlayerChatMessage;";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.client.ForgeClientEvents");
    private static MethodTypeDesc mt(String d){return MethodTypeDesc.ofDescriptor(d);}
    private static void calls(TransformPlan p,String owner,String method,int expected,String name,java.util.function.BiPredicate<CodeBuilder,CodeElement> callback){
        p.add(owner,85,"Forge client event",name,(cf,model)->{
            int[] count={0};var raw=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(method),(b,e)->{
                if(callback.test(b,e))count[0]++;else b.with(e);
            }));if(count[0]!=expected)throw new IOException(name+" expected "+expected+" anchors, found "+count[0]);return raw;
        });
    }
    static void add(TransformPlan p){
        calls(p,C+"Minecraft","renderFrame",1,"real render tick",(b,e)->{
            if(!(e instanceof InvokeInstruction call) || !call.owner().asInternalName().equals(C+"renderer/GameRenderer") || !call.name().equalsString("render"))return false;
            b.iconst_1().invokestatic(HOOK,"renderTick",mt("(Z)V")).with(e).iconst_0().invokestatic(HOOK,"renderTick",mt("(Z)V"));return true;
        });
        calls(p,C+"MouseHandler","onScroll",1,"ingame scroll decision",(b,e)->{
            if(!(e instanceof StoreInstruction st) || st.typeKind()!=TypeKind.INT || st.slot()!=15)return false;
            var pass=b.newLabel();b.with(e).aload(0).dload(10).dload(12).aload(14).invokestatic(HOOK,"wheel",mt("(L"+C+"MouseHandler;DDLorg/joml/Vector2ic;)Z")).ifeq(pass).return_().labelBinding(pass);return true;
        });
        String atlas=C+"renderer/texture/TextureAtlas";
        calls(p,atlas,"upload",1,"stitched atlas",(b,e)->{
            if(!(e instanceof ReturnInstruction))return false;b.aload(0).invokestatic(HOOK,"texture",mt("(L"+atlas+";)V")).with(e);return true;
        });
        String models=C+"resources/model/ModelManager",bakery="L"+C+"resources/model/ModelBakery;",future="Ljava/util/concurrent/CompletableFuture;";
        calls(p,models,"loadModels",1,"baking input",(b,e)->{
            if(!(e instanceof ReturnInstruction))return false;b.aload(2).invokestatic(HOOK,"remember",mt("("+future+bakery+")"+future)).with(e);return true;
        });
        calls(p,models,"apply",1,"baking completion",(b,e)->{
            if(!(e instanceof ReturnInstruction))return false;
            String result="L"+C+"resources/model/ModelBakery$BakingResult;";
            b.aload(0).aload(1).aload(1).invokevirtual(ClassDesc.ofInternalName(models+"$ReloadState"),"bakedModels",mt("()"+result))
                .invokestatic(HOOK,"baked",mt("(L"+models+";Ljava/lang/Object;"+result+")V")).with(e);return true;
        });
        String colors=C+"color/block/BlockColors",tints=C+"color/item/ItemTintSources";
        calls(p,colors,"createDefault",1,"block tint registrations",(b,e)->{
            if(!(e instanceof ReturnInstruction))return false;
            b.dup().invokestatic(HOOK,"blockColors",mt("(L"+colors+";)V")).with(e);return true;
        });
        calls(p,tints,"bootstrap",1,"item tint registrations",(b,e)->{
            if(!(e instanceof ReturnInstruction))return false;
            var mapper=ClassDesc.of("net.minecraft.util.ExtraCodecs$LateBoundIdMapper");
            b.getstatic(ClassDesc.ofInternalName(tints),"ID_MAPPER",mapper).invokestatic(HOOK,"itemColors",MethodTypeDesc.of(ConstantDescs.CD_void,mapper)).with(e);return true;
        });
        String connection=C+"multiplayer/ClientPacketListener";
        p.add(connection,85,"Forge chat","outgoing text",(cf,model)->{
            int[] count={0};var out=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().equalsString("sendChat"),(method,el)->{
                if(!(el instanceof CodeModel code)){method.with(el);return;}
                count[0]++;boolean[] first={true};method.transformCode(code,(b,entry)->{if(first[0] && entry instanceof Instruction){first[0]=false;
                    var ok=b.newLabel();b.aload(1).invokestatic(HOOK,"outgoing",mt("(Ljava/lang/String;)Ljava/lang/String;")).dup().ifnonnull(ok).pop().return_().labelBinding(ok).astore(1);
                }b.with(entry);});
            }));if(count[0]!=1)throw new IOException("Changed chat entry");return out;
        });
        String chat=C+"multiplayer/chat/ChatListener";
        p.add(chat,84,"NeoForge chat","incoming system message",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("handleSystemMessage") && md.methodType().equalsString("("+CHAT+"Z)V"),
                CodeTransform.ofStateful(()->new CodeTransform(){
                    public void atStart(CodeBuilder b){hits[0]++;var ok=b.newLabel();b.aload(1).iload(2).invokestatic(HOOK,"systemText",mt("("+CHAT+"Z)"+CHAT)).dup().ifnonnull(ok).pop().return_().labelBinding(ok).astore(1);}
                    public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                })));if(hits[0]!=1)throw new IllegalStateException("Changed system chat method");return bytes;
        });
        calls(p,chat,"showMessageToPlayer",2,"signed chat display",(b,e)->{
            if(!(e instanceof InvokeInstruction i)||!i.name().equalsString("addPlayerMessage"))return false;
            int tag=b.allocateLocal(TypeKind.REFERENCE),sig=b.allocateLocal(TypeKind.REFERENCE);var ok=b.newLabel();
            b.astore(tag).astore(sig).aload(1).aload(2).invokestatic(HOOK,"received",mt("("+CHAT+BOUND+SIGNED+")"+CHAT)).dup().ifnonnull(ok)
             .pop2().iconst_0().ireturn().labelBinding(ok).aload(sig).aload(tag).with(e);return true;
        });
        p.add(chat,86,"Forge chat","disguised chat display",(cf,model)->{
            int[] hits={0};var out=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().stringValue().contains("handleDisguisedChatMessage") && !m.methodName().equalsString("handleDisguisedChatMessage"),(method,el)->{
                if(!(el instanceof CodeModel code)){method.with(el);return;}
                var m=code.parent().orElseThrow();int[] index={1};int boundSlot=-1;
                for(var t:m.methodTypeSymbol().parameterList()){if(t.descriptorString().equals(BOUND))boundSlot=index[0];index[0]+=TypeKind.from(t).slotSize();}
                int slot=boundSlot;method.transformCode(code,(b,e)->{
                    b.with(e);if(e instanceof InvokeInstruction i && i.name().equalsString("decorate") && slot>=0){
                        hits[0]++;var ok=b.newLabel();b.aload(slot).aconst_null().invokestatic(HOOK,"received",mt("("+CHAT+BOUND+SIGNED+")"+CHAT)).dup().ifnonnull(ok).pop().iconst_0().ireturn().labelBinding(ok);
                    }
                });
            }));if(hits[0]!=1)throw new IOException("Changed disguised chat anchor "+hits[0]);return out;
        });
        calls(p,C+"gui/Hud","extractChat",1,"chat position",(b,e)->{
            if(!(e instanceof InvokeInstruction call)||!call.name().equalsString("extractRenderState")||!call.owner().asInternalName().equals(C+"gui/components/ChatComponent"))return false;
            b.aload(2).invokestatic(HOOK,"chatOverlay",mt("(L"+C+"gui/components/ChatComponent;"+call.type().stringValue().substring(1,call.type().stringValue().length()-2)+"L"+C+"DeltaTracker;)V"));return true;
        });
        String bosses=C+"gui/components/BossHealthOverlay";p.add(bosses,85,"Forge HUD","boss bar increment",(cf,model)->{
            int[] hits={0,0};var out=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().equalsString("extractRenderState"),(method,el)->{
                if(!(el instanceof CodeModel code)){method.with(el);return;}
                int[] increment={-1};Label[] skip={null};method.transformCode(code,(b,e)->{
                    if(e instanceof StoreInstruction st && st.slot()==8 && st.typeKind()==TypeKind.INT){
                        hits[0]++;b.with(e);increment[0]=b.allocateLocal(TypeKind.LONG);skip[0]=b.newLabel();
                        b.aload(1).aload(6).iload(7).iload(8).bipush(19).invokestatic(HOOK,"boss",mt("(L"+C+"gui/GuiGraphicsExtractor;L"+C+"gui/components/LerpingBossEvent;III)J")).lstore(increment[0])
                         .lload(increment[0]).lconst_0().lcmp().iflt(skip[0]);return;
                    }
                    if(e instanceof StoreInstruction st && st.slot()==4 && st.typeKind()==TypeKind.INT && increment[0]>=0){
                        hits[1]++;b.pop().labelBinding(skip[0]).iload(8).lload(increment[0]).l2i().iadd().istore(4);return;
                    }
                    b.with(e);
                });
            }));if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed boss bar layout");return out;
        });
    }
}
