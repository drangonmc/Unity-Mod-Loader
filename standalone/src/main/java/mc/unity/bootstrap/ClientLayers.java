package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

final class ClientLayers {
    static void add(TransformPlan plan){
        String client="net/minecraft/client/",gfx=client+"gui/GuiGraphicsExtractor",gui=client+"gui/Gui",
            screen=client+"gui/screens/Screen",minecraft=client+"Minecraft",
            container=client+"gui/screens/inventory/AbstractContainerScreen",input=client+"player/ClientInput";
        var layers=ClassDesc.of("net.minecraftforge.client.gui.overlay.ForgeLayerInstance");
        keyInput(plan,client,input);
        String level=client+"multiplayer/ClientLevel";
        plan.add(level,TransformPlan.Stage.EXTENSIONS,13,"Forge tint resolvers","block tint caches",(cf,m)->{
            int[] matches={0};
            byte[] bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("lambda$new$0") &&
                method.methodType().equalsString("(Lit/unimi/dsi/fastutil/objects/Object2ObjectArrayMap;)V"),(c,e)->{
                if(e instanceof ReturnInstruction){
                    matches[0]++;
                    c.aload(0).aload(1).invokestatic(ClassDesc.of("net.minecraftforge.client.ColorResolverManager"),
                        "registerBlockTintCaches",mt("("+ref(level)+"Ljava/util/Map;)V"));
                }
                c.with(e);
            }));
            if(matches[0]!=1)throw new IOException("Changed tint cache initialization");
            return bytes;
        });
        plan.add(gui,TransformPlan.Stage.EXTENSIONS,13,"Forge screens","GUI layer stack",(cf,model)->{
            if(!model.superclass().orElseThrow().asSymbol().equals(CD_Object))
                throw new IOException("Unexpected GUI superclass");
            int[] init={0};
            var bytes=cf.transformClass(model,(out,element)->{
                if(element instanceof Superclass){out.withSuperclass(layers);return;}
                if(element instanceof MethodModel m && m.methodName().equalsString("<init>")){
                    out.transformMethod(m,MethodTransform.transformingCode((c,e)->{
                        if(e instanceof InvokeInstruction i && i.owner().asSymbol().equals(CD_Object) && i.name().equalsString("<init>")){
                            init[0]++;
                            c.aload(1).invokespecial(layers,"<init>",MethodTypeDesc.of(CD_void,type(minecraft)));
                        }else c.with(e);
                    }));
                }else out.with(element);
            });
            if(init[0]!=1)throw new IOException("Unexpected GUI initializer count "+init[0]);
            return cf.transformClass(cf.parse(bytes),ClassTransform.endHandler(c->c.withMethodBody("setScreenInternal",
                MethodTypeDesc.of(CD_void,type(screen)),ClassFile.ACC_PROTECTED,
                code->code.aload(0).aload(1).putfield(type(gui),"screen",type(screen)).return_())));
        });
        entry(plan,gui,"setScreen","("+ref(screen)+")V",c->c.aload(0).invokevirtual(type(gui),"clearLayers",mt("()V")));
        call(plan,minecraft,"resizeGui",screen,"resize",1,(c,i)->{
            int height=c.allocateLocal(TypeKind.INT),width=c.allocateLocal(TypeKind.INT);
            c.istore(height).istore(width).iload(width).iload(height).with(i)
                .aload(0).getfield(type(minecraft),"gui",type(gui)).iload(width).iload(height)
                .invokevirtual(type(gui),"resizeLayers",i.typeSymbol());
        });
        var factory=ClassDesc.of("net.minecraftforge.client.event.ForgeEventFactoryClient");
        var callback=mt("("+ref(container)+ref(gfx)+"II)V");
        call(plan,container,"extractContents",screen,"extractRenderState",1,(c,i)->c.with(i)
            .aload(0).aload(1).iload(2).iload(3).invokestatic(factory,"onContainerRenderBackground",callback));
        call(plan,container,"extractContents","org/joml/Matrix3x2fStack","popMatrix",1,(c,i)->c
            .aload(0).aload(1).iload(2).iload(3).invokestatic(factory,"onContainerRenderForeground",callback).with(i));
    }
    private static void keyInput(TransformPlan plan,String client,String input){
        call(plan,client+"player/LocalPlayer","aiStep",input,"tick",1,(c,i)->c.dup().with(i).aload(0).swap()
            .invokestatic(ClassDesc.of("net.minecraftforge.client.ForgeHooksClient"),"onMovementInputUpdate",
                mt("("+ref(PLAYER)+ref(input)+")V")));
    }
}
