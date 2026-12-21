package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.constant.*;

final class HandRendering {
    static void add(TransformPlan plan){
        String leaf="(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V";
        var event=MethodTypeDesc.ofDescriptor("(Lnet/minecraft/world/InteractionHand;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFFFLnet/minecraft/world/item/ItemStack;)Z");
        plan.add("net/minecraft/client/renderer/ItemInHandRenderer",TransformPlan.Stage.PLUGIN_API, 21,"Forge first-person hand","submitArmWithItem",(cf,model)->{
            int[] found={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("submitArmWithItem") && m.methodType().equalsString(leaf),
                new CodeTransform(){
                    public void atStart(CodeBuilder c){
                        found[0]++;var render=c.newLabel();
                        c.aload(4).aload(8).aload(9).iload(10).fload(2).fload(3).fload(5).fload(7).aload(6)
                            .invokestatic(ClassDesc.of("mc.unity.client.ForgeClientEvents"),"skipHand",event).ifeq(render).return_().labelBinding(render);
                    }
                    public void accept(CodeBuilder c,CodeElement element){c.with(element);}
                }));
            if(found[0]!=1)throw new IOException("Changed Minecraft 26.2 hand renderer signature");
            return bytes;
        });
    }
}
