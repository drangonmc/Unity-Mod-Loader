package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.Arrays;
import static java.lang.constant.ConstantDescs.*;

final class TooltipPatches {
    private static final String G="net/minecraft/client/gui/GuiGraphicsExtractor",GUI="L"+G+";",
        FONT="Lnet/minecraft/client/gui/Font;", LIST="Ljava/util/List;", OPT="Ljava/util/Optional;",
        STYLE="Lnet/minecraft/resources/Identifier;", STACK="Lnet/minecraft/world/item/ItemStack;",
        BASE="net/minecraft/client/gui/screens/inventory/tooltip/", POSITION="L"+BASE+"ClientTooltipPositioner;",
        COMPONENT="L"+BASE+"ClientTooltipComponent;", SOURCE="Lnet/minecraft/world/inventory/tooltip/TooltipComponent;";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.client.TooltipBridge"), GRAPHICS=ClassDesc.ofInternalName(G);
    private static final ClassDesc PRE=ClassDesc.of("mc.unity.client.TooltipBridge$Layout");
    private static MethodTypeDesc mt(String value){return MethodTypeDesc.ofDescriptor(value);}

    static void add(TransformPlan plan){
        plan.add(BASE+"ClientTooltipComponent",TransformPlan.Stage.EXTENSIONS, 26,"NeoForge tooltip","component factories",(cf,model)->{
            int[] count={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("create")&&m.methodType().equalsString("("+SOURCE+")"+COMPONENT),
                CodeTransform.ofStateful(()->new CodeTransform(){
                    public void atStart(CodeBuilder b){count[0]++;var original=b.newLabel();
                        b.aload(0).invokestatic(HOOK,"component",mt("("+SOURCE+")"+COMPONENT)).dup().ifnull(original).areturn().labelBinding(original).pop();}
                    public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                })));
            if(count[0]!=1)throw new IOException("Changed native tooltip factory");return bytes;
        });
        plan.add(G,TransformPlan.Stage.EXTENSIONS, 26,"NeoForge tooltip","scheduling, layout and background",(cf,model)->{
            int[] hits=new int[6];
            var result=cf.transformClass(model,ClassTransform.transformingMethods(m->true,(method,el)->{
                if(!(el instanceof CodeModel body)){method.with(el);return;}
                var md=body.parent().orElseThrow();String name=md.methodName().stringValue(),sig=md.methodType().stringValue();
                boolean image=name.equals("setTooltipForNextFrame") && sig.equals("("+FONT+LIST+OPT+"II"+STYLE+")V");
                boolean text=name.equals("setComponentTooltipForNextFrame") && sig.equals("("+FONT+LIST+"II"+STYLE+")V");
                boolean item=name.equals("setTooltipForNextFrame") && sig.equals("("+FONT+STACK+"II)V");
                boolean draw=name.equals("tooltip") && sig.equals("("+FONT+LIST+"II"+POSITION+STYLE+")V");
                method.transformCode(body,new CodeTransform(){
                    public void atStart(CodeBuilder b){
                        if(image||text){
                            hits[image?0:1]++;
                            int x=image?4:3;var vanilla=b.newLabel();var cancel=b.newLabel();
                            b.aload(0).aload(1).aload(2);
                            if(image)b.aload(3);else b.invokestatic(ClassDesc.of("java.util.Optional"),"empty",mt("()"+OPT));
                            b.iload(x).invokestatic(HOOK,"gather",mt("("+GUI+FONT+LIST+OPT+"I)"+LIST)).dup().ifnull(vanilla);
                            int components=b.allocateLocal(TypeKind.REFERENCE);
                            b.astore(components).aload(components).invokeinterface(ClassDesc.of("java.util.List"),"isEmpty",mt("()Z")).ifne(cancel)
                                .aload(0).aload(1).aload(components).iload(x).iload(x+1)
                                .getstatic(ClassDesc.ofInternalName(BASE+"DefaultTooltipPositioner"),"INSTANCE",ClassDesc.ofDescriptor(POSITION)).aload(x+2).iconst_0()
                                .invokevirtual(GRAPHICS,"setTooltipForNextFrameInternal",mt("("+FONT+LIST+"II"+POSITION+STYLE+"Z)V"))
                                .labelBinding(cancel).return_().labelBinding(vanilla).pop();
                        }
                        if(draw){
                            hits[2]++;
                            var original=b.newLabel();var allow=b.newLabel();int e=b.allocateLocal(TypeKind.REFERENCE);
                            b.aload(0).aload(1).aload(2).iload(3).iload(4).aload(5).aload(6)
                                .invokestatic(HOOK,"pre",mt("("+GUI+FONT+LIST+"II"+POSITION+STYLE+")"+PRE.descriptorString())).astore(e).aload(e).ifnull(original)
                                .aload(e).invokevirtual(PRE,"isCanceled",mt("()Z")).ifeq(allow).return_().labelBinding(allow)
                                .aload(e).invokevirtual(PRE,"getFont",mt("()"+FONT)).astore(1)
                                .aload(e).invokevirtual(PRE,"getX",mt("()I")).istore(3).aload(e).invokevirtual(PRE,"getY",mt("()I")).istore(4)
                                .aload(e).invokevirtual(PRE,"style",mt("()"+STYLE)).astore(6).labelBinding(original);
                        }
                    }
                    public void accept(CodeBuilder b,CodeElement e){
                        if(item && e instanceof InvokeInstruction call && call.name().equalsString("setTooltipForNextFrame")){
                            hits[3]++;b.aload(2).invokestatic(HOOK,"schedule",mt("("+GUI+FONT+LIST+OPT+"II"+STYLE+STACK+")V"));return;
                        }
                        if(name.equals("setTooltipForNextFrameInternal") && e instanceof FieldInstruction fld && fld.opcode()==Opcode.PUTFIELD && fld.name().equalsString("deferredTooltip")){
                            hits[4]++;b.invokestatic(HOOK,"capture",mt("(Ljava/lang/Runnable;)Ljava/lang/Runnable;"));
                        }
                        if(draw && e instanceof InvokeInstruction call && call.name().equalsString("extractTooltipBackground")){
                            hits[5]++;b.aload(1).aload(2).invokestatic(HOOK,"background",mt("("+GUI+"IIII"+STYLE+FONT+LIST+")V"));return;
                        }
                        b.with(e);
                    }
                });
            }));
            if(!Arrays.equals(hits,new int[]{1,1,1,1,1,1}))throw new IOException("Changed 26.2 tooltip anchors "+Arrays.toString(hits));
            return result;
        });
    }
}

