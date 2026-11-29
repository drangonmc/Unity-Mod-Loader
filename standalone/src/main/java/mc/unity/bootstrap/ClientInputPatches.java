package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

final class ClientInputPatches {
    private static final String CLIENT="net/minecraft/client/", GUI=CLIENT+"gui/Gui", SCREEN=CLIENT+"gui/screens/Screen", HUD=CLIENT+"gui/Hud";
    private static final ClassDesc SCREENS=ClassDesc.of("mc.unity.client.ScreenInputs");
    private static final ClassDesc LAYERS=ClassDesc.of("net.minecraftforge.client.gui.overlay.ForgeLayeredDraw");
    private static final ClassDesc ID=ClassDesc.of("net.minecraft.resources.Identifier");
    private static final String GFX="L"+CLIENT+"gui/GuiGraphicsExtractor;", DELTA="L"+CLIENT+"DeltaTracker;";
    private static MethodTypeDesc mt(String type){return MethodTypeDesc.ofDescriptor(type);}
    private record Input(String method, String hook,String args) {}
    private static final String BUTTON="L"+CLIENT+"input/MouseButtonEvent;";
    private static final Map<String,Input> INPUTS=Map.of(
        "mouseClicked", new Input("onButton","click",BUTTON+"Z"),
        "mouseReleased",new Input("onButton","release",BUTTON),
        "mouseScrolled",new Input("onScroll","scroll","DDDD"),
        "mouseDragged",new Input("handleAccumulatedMovement","drag",BUTTON+"DD"));
    private static final Map<String,String> OVERLAYS=Map.ofEntries(
        Map.entry("extractCameraOverlays","CAMERA_OVERLAY"),Map.entry("extractCrosshair","CROSSHAIR"),
        Map.entry("extractHotbarAndDecorations","HOTBAR_AND_DECOS"),Map.entry("extractEffects","POTION_EFFECTS"),
        Map.entry("extractBossOverlay","BOSS_OVERLAY"),Map.entry("extractSleepOverlay","SLEEP_OVERLAY"),
        Map.entry("extractDemoOverlay","DEMO_OVERLAY"),Map.entry("extractScoreboardSidebar","SCOREBOARD"),
        Map.entry("extractOverlayMessage","HOTBAR_MESSAGE"),Map.entry("extractTitle","TITLE_OVERLAY"),
        Map.entry("extractChat","CHAT_OVERLAY"),Map.entry("extractTabList","TAB_LIST"));

    static void add(TransformPlan plan) {
        plan.add(CLIENT+"input/InputQuirks",82,"NeoForge key modifiers","operating system flag",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,(c,e)->{
                if(e instanceof FieldModel f && f.fieldName().equalsString("ON_OSX") && f.fieldType().equalsString("Z")){
                    hits[0]++;c.transformField(f,(field,element)->{
                        if(element instanceof AccessFlags flags)field.withFlags((flags.flagsMask() & ~(ClassFile.ACC_PRIVATE|ClassFile.ACC_PROTECTED)) | ClassFile.ACC_PUBLIC);
                        else field.with(element);
                    });
                }else c.with(e);
            });
            if(hits[0]!=1)throw new IOException("Changed InputQuirks.ON_OSX");return bytes;
        });
        ClassDesc mapping=ClassDesc.of("net.minecraft.client.KeyMapping");
        ClassDesc modifier=ClassDesc.of("net.neoforged.neoforge.client.settings.KeyModifier");
        ClassDesc key=ClassDesc.of("com.mojang.blaze3d.platform.InputConstants$Key");
        String md=modifier.descriptorString(), kd=key.descriptorString(), km=mapping.descriptorString();
        plan.add(CLIENT+"KeyMapping",82,"Unity client screens","modifier conflicts",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(c->{
            c.withField("unityModifier",modifier,ClassFile.ACC_PRIVATE);
            var component=ClassDesc.of("net.minecraft.network.chat.Component");
            c.withMethodBody("getDisplayName",mt("()"+component.descriptorString()),ClassFile.ACC_PUBLIC,b->b.aload(0)
                .invokevirtual(mapping,"getName",mt("()Ljava/lang/String;")).invokestatic(component,"translatable",
                    mt("(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"),true).areturn());
            c.withMethodBody("setToDefault",mt("()V"),ClassFile.ACC_PUBLIC,b->b.aload(0)
                .getstatic(modifier,"NONE",modifier).aload(0).invokevirtual(mapping,"getDefaultKey",mt("()"+kd))
                .invokevirtual(mapping,"setKeyModifierAndCode",mt("("+md+kd+")V")).return_());
            c.withMethodBody("getKey",mt("()"+kd),ClassFile.ACC_PUBLIC,b->b.aload(0).getfield(mapping,"key",key).areturn());
            c.withMethodBody("getKeyModifier",mt("()"+md),ClassFile.ACC_PUBLIC,b->{
                var found=b.newLabel();b.aload(0).getfield(mapping,"unityModifier",modifier).dup().ifnonnull(found).pop().getstatic(modifier,"NONE",modifier).labelBinding(found).areturn();
            });
            c.withMethodBody("setKeyModifierAndCode",mt("("+md+kd+")V"),ClassFile.ACC_PUBLIC,b->{
                var set=b.newLabel();b.aload(1).aload(2).invokevirtual(modifier,"matches",mt("("+kd+")Z")).ifeq(set)
                    .getstatic(modifier,"NONE",modifier).astore(1).labelBinding(set).aload(0).aload(1).putfield(mapping,"unityModifier",modifier)
                    .aload(0).aload(2).invokevirtual(mapping,"setKey",mt("("+kd+")V")).return_();
            });
            c.withMethodBody("hasKeyModifierConflict",mt("("+km+")Z"),ClassFile.ACC_PUBLIC,b->{
                var yes=b.newLabel();b.aload(0).invokevirtual(mapping,"getKeyModifier",mt("()"+md)).aload(1).getfield(mapping,"key",key)
                    .invokevirtual(modifier,"matches",mt("("+kd+")Z")).ifne(yes).aload(1).invokevirtual(mapping,"getKeyModifier",mt("()"+md))
                    .aload(0).getfield(mapping,"key",key).invokevirtual(modifier,"matches",mt("("+kd+")Z")).ireturn().labelBinding(yes).iconst_1().ireturn();
            });
        })));
        String bindScreen=CLIENT+"gui/screens/options/controls/KeyBindsScreen";
        plan.add(bindScreen,82,"Unity client screens","modifier capture state",(cf,model)->{
            var owner=ClassDesc.ofInternalName(bindScreen);
            var withFields=cf.transformClass(model,ClassTransform.endHandler(c->{
                c.withField("lastPressedModifier",key,ClassFile.ACC_PRIVATE);
                c.withField("lastPressedKey",key,ClassFile.ACC_PRIVATE);
                c.withField("isLastKeyHeldDown",ConstantDescs.CD_boolean,ClassFile.ACC_PRIVATE);
                c.withField("isLastModifierHeldDown",ConstantDescs.CD_boolean,ClassFile.ACC_PRIVATE);
                c.withField("ignoreNextRelease",ConstantDescs.CD_boolean,0);
            }));
            int[] hits={0};
            var out=cf.transformClass(cf.parse(withFields),ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<init>"),(b,e)->{
                if(e instanceof ReturnInstruction){
                    hits[0]++;
                    for(String field:List.of("lastPressedModifier","lastPressedKey"))
                        b.aload(0).getstatic(ClassDesc.of("com.mojang.blaze3d.platform.InputConstants"),"UNKNOWN",key).putfield(owner,field,key);
                }
                b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed key binding screen constructor");return out;
        });
        plan.add(CLIENT+"MouseHandler",82,"Unity client input","screen mouse events",(cf,model)->{
            var hits=new HashSet<String>();
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(m->INPUTS.values().stream().anyMatch(i->m.methodName().equalsString(i.method)),
                (builder,element)->{
                    if(!(element instanceof CodeModel code)){builder.with(element);return;}
                    var method=code.parent().orElseThrow().methodName().stringValue();
                    builder.transformCode(code,(b,e)->{
                        if(e instanceof InvokeInstruction call){
                            var name=call.name().stringValue();var input=INPUTS.get(name);
                            if(input!=null && input.method.equals(method) && call.owner().asInternalName().equals(SCREEN) && call.type().equalsString("("+input.args+")Z")){
                                if(!hits.add(name))throw new IllegalStateException("Duplicate screen mouse call "+name);
                                input(b,call,input);return;
                            }
                            if(method.equals("onButton") && name.equals("onInputReceived") && call.owner().asInternalName().endsWith("/FramerateLimitTracker")){
                                if(!hits.add("raw"))throw new IllegalStateException("Duplicate mouse activation");
                                b.with(e);
                                var keep=b.newLabel();b.aload(3).iload(4).invokestatic(ClassDesc.of("net.minecraftforge.client.event.InputEvent$MouseButton$Pre"),"fire",
                                    mt("(L"+CLIENT+"input/MouseButtonInfo;I)Z")).ifeq(keep).return_().labelBinding(keep);
                                return;
                            }
                        }
                        b.with(e);
                    });
                }));
            if(hits.size()!=INPUTS.size()+1)throw new IOException("Changed mouse anchors "+hits);
            return bytes;
        });
        plan.add(HUD,82,"Unity client HUD","vanilla overlay ordering",(cf,model)->{
            var hits=new HashSet<String>();
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("extractRenderState") && m.methodType().equalsString("("+GFX+DELTA+")V"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals(HUD) && call.type().equalsString("("+GFX+DELTA+")V")){
                    var anchor=OVERLAYS.get(call.name().stringValue());
                    if(anchor!=null){
                        if(!hits.add(anchor))throw new IllegalStateException("Duplicate HUD anchor "+anchor);
                        var draw=b.newLabel();var after=b.newLabel();
                        b.getstatic(LAYERS,anchor,ID).aload(1).aload(2).invokestatic(LAYERS,"before",mt("("+ID.descriptorString()+GFX+DELTA+")Z"))
                            .ifne(draw).pop().pop().pop().goto_(after).labelBinding(draw).with(e).labelBinding(after)
                            .getstatic(LAYERS,anchor,ID).aload(1).aload(2).invokestatic(LAYERS,"after",mt("("+ID.descriptorString()+GFX+DELTA+")V"));
                        return;
                    }
                }b.with(e);
            }));
            if(hits.size()!=OVERLAYS.size())throw new IOException("Changed native HUD anchors "+hits);
            return bytes;
        });
        screenLifecycle(plan);
        keyboard(plan);
        plan.add(GUI,82,"Unity client screens","screen opening and closing",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("setScreen") && m.methodType().equalsString("(L"+SCREEN+";)V"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(SCREEN) && i.name().equalsString("removed")){
                    hits[0]++;var vanilla=b.newLabel();var done=b.newLabel();
                    b.invokestatic(SCREENS,"openListening",mt("()Z")).ifeq(vanilla).pop().goto_(done).labelBinding(vanilla).with(e).labelBinding(done);return;
                }
                if(e instanceof FieldInstruction i && i.opcode()==Opcode.PUTFIELD && i.owner().asInternalName().equals(GUI) && i.name().equalsString("screen")){
                    hits[1]++;var vanilla=b.newLabel();var set=b.newLabel();
                    b.invokestatic(SCREENS,"openListening",mt("()Z")).ifeq(vanilla).pop().pop().aload(0).invokevirtual(ClassDesc.ofInternalName(GUI),"screen",mt("()L"+SCREEN+";")).aload(1)
                        .invokestatic(SCREENS,"opening",mt("(L"+SCREEN+";L"+SCREEN+";)L"+SCREEN+";")).astore(1)
                        .aload(1).aload(0).invokevirtual(ClassDesc.ofInternalName(GUI),"screen",mt("()L"+SCREEN+";")).if_acmpne(set).return_()
                        .labelBinding(set).aload(0).aload(1).labelBinding(vanilla).with(e);return;
                }b.with(e);
            }));if(hits[0]!=1 || hits[1]!=1)throw new IOException("Changed screen switch anchors "+Arrays.toString(hits));return bytes;
        });
    }
    private static void keyboard(TransformPlan plan){
        var spec=Map.of("keyPressed",new Input("keyPress","key","L"+CLIENT+"input/KeyEvent;"),
                        "keyReleased",new Input("keyPress","up","L"+CLIENT+"input/KeyEvent;"),
                        "charTyped",new Input("charTyped","typed","L"+CLIENT+"input/CharacterEvent;"));
        plan.add(CLIENT+"KeyboardHandler",82,"Unity client screens","screen keys and text",(cf,model)->{
            var found=new HashSet<String>();
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("keyPress") || m.methodName().equalsString("charTyped"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals(SCREEN)){
                    var name=call.name().stringValue();var target=spec.get(name);
                    if(target!=null && call.type().equalsString("("+target.args+")Z")){
                        if(!found.add(name))throw new IllegalStateException("Duplicate key handler "+name);
                        input(b,call,target);return;
                    }
                }
                b.with(e);
            }));if(found.size()!=spec.size())throw new IOException("Changed keyboard handlers "+found);return bytes;
        });
    }
    private static void screenLifecycle(TransformPlan plan){
        plan.add(SCREEN,82,"Unity client screens","initialization brackets",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodName().equalsString("init") && m.methodType().equalsString("(II)V") || m.methodName().equalsString("rebuildWidgets"),(builder,element)->{
                if(!(element instanceof CodeModel code)){builder.with(element);return;}
                builder.transformCode(code,new CodeTransform(){
                    Label post;
                    public void accept(CodeBuilder b,CodeElement e){
                        if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals(SCREEN) && call.type().equalsString("()V")){
                            if(call.name().equalsString("init")){
                                hits[0]++;post=b.newLabel();var vanilla=b.newLabel();
                                b.dup().invokestatic(SCREENS,"initPre",mt("(L"+SCREEN+";)Z")).ifeq(vanilla).pop().goto_(post).labelBinding(vanilla);
                            }else if(call.name().equalsString("setInitialFocus") && post!=null){
                                hits[1]++;b.with(e).labelBinding(post).aload(0).invokestatic(SCREENS,"initPost",mt("(L"+SCREEN+";)V"));post=null;return;
                            }
                        }
                        b.with(e);
                    }
                });
            }));if(hits[0]!=2 || hits[1]!=2)throw new IOException("Changed screen initialization brackets "+Arrays.toString(hits));return bytes;
        });
        for(boolean container:List.of(false,true)){
            String target=container?CLIENT+"gui/screens/inventory/AbstractContainerScreen":SCREEN;
            String method=container?"extractRenderState":"extractRenderStateWithTooltipAndSubtitles";
            String anchor=container?"extractContents":"extractBackground";
            String args="("+GFX+"IIF)V";
            plan.add(target,82,"Unity client screens",anchor,(cf,model)->{
                int[] hits={0};
                var data=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(method) && m.methodType().equalsString(args),(b,e)->{
                    b.with(e);
                    if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals(target) && call.name().equalsString(anchor) && call.type().equalsString(args)){
                        hits[0]++;b.aload(0).aload(1).iload(2).iload(3).fload(4).invokestatic(SCREENS,container?"foreground":"background",mt("(L"+SCREEN+";"+GFX+"IIF)V"));
                    }
                }));if(hits[0]!=1)throw new IOException("Changed render anchor "+anchor);return data;
            });
        }
    }
    /** Keep the actual Screen invocation available to Fabric and author Mixin call-site injections. */
    private static void input(CodeBuilder b, InvokeInstruction call,Input input){
        var types=new ArrayList<TypeKind>();types.add(TypeKind.REFERENCE);
        for(var arg:mt("("+input.args+")Z").parameterList())types.add(TypeKind.from(arg));
        int[] slots=new int[types.size()];
        for(int i=slots.length-1;i>=0;i--){slots[i]=b.allocateLocal(types.get(i));b.storeLocal(types.get(i),slots[i]);}
        Runnable load=()->{for(int i=0;i<slots.length;i++)b.loadLocal(types.get(i),slots[i]);};
        var draw=b.newLabel();var done=b.newLabel();var parameters="(L"+SCREEN+";"+input.args;
        load.run();b.invokestatic(SCREENS,input.hook+"Pre",mt(parameters+")Z")).ifeq(draw).iconst_1().goto_(done).labelBinding(draw);
        load.run();b.with(call);int handled=b.allocateLocal(TypeKind.INT);b.istore(handled);
        load.run();b.iload(handled).invokestatic(SCREENS,input.hook+"Post",mt(parameters+"Z)Z")).labelBinding(done);
    }
}
