package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.List;
import static java.lang.constant.ConstantDescs.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

final class ClientRenderState {
    private static final String RENDER="net/minecraft/client/renderer/",
        MAP=RENDER+"state/MapRenderState",DECOR=MAP+"$MapDecorationRenderState",
        MODEL=RENDER+"entity/state/EntityRenderState",RENDERER=RENDER+"entity/EntityRenderer",
        SAVED="net/minecraft/world/level/saveddata/maps/",DATA=SAVED+"MapItemSavedData";
    private static final ClassDesc BASE=ClassDesc.of("net.neoforged.neoforge.client.renderstate.BaseRenderState");
    private static final ClassDesc EVENTS=ClassDesc.of("net.neoforged.neoforge.client.renderstate.RenderStateExtensions");
    static void add(TransformPlan plan){
        for(String type:List.of(MODEL,MAP,DECOR)){
            plan.add(type,TransformPlan.Stage.PLATFORM_ABI,5,"NeoForge rendering","render state storage",(cf,m)->{
                if(!m.superclass().orElseThrow().asSymbol().equals(CD_Object))
                    throw new IOException("Unexpected superclass for "+type);
                int[] matches={0};
                var bytes=cf.transformClass(m,(out,element)->{
                    if(element instanceof Superclass){out.withSuperclass(BASE);return;}
                    if(element instanceof MethodModel ctor && ctor.methodName().equalsString("<init>")){
                        out.transformMethod(ctor,MethodTransform.transformingCode((c,e)->{
                            if(e instanceof InvokeInstruction i && i.name().equalsString("<init>") && i.owner().asSymbol().equals(CD_Object)){
                                matches[0]++;c.invokespecial(BASE,"<init>",mt("()V"));
                            }else c.with(e);
                        }));
                    }else out.with(element);
                });
                if(matches[0]!=1)throw new IOException("Unexpected render state constructors "+type+" "+matches[0]);
                return bytes;
            });
        }
        call(plan,RENDERER,"createRenderState",RENDERER,"finalizeRenderState",1,(c,i)->{
            int state=c.allocateLocal(TypeKind.REFERENCE);
            c.dup().astore(state).with(i).aload(0).aload(1).aload(state)
                .invokestatic(EVENTS,"onUpdateEntityRenderState",mt("("+ref(RENDERER)+ref(ENTITY)+ref(MODEL)+")V"));
        });
        String renderer=RENDER+"MapRenderer";
        call(plan,renderer,"extractRenderState","java/util/List","clear",1,(c,i)->
            c.with(i).aload(2).aload(3).invokestatic(EVENTS,"onUpdateMapRenderState",mt("("+ref(DATA)+ref(MAP)+")V")));
        call(plan,renderer,"extractRenderState",renderer,"extractDecorationRenderState",1,(c,i)->{
            int decoration=c.allocateLocal(TypeKind.REFERENCE),state=c.allocateLocal(TypeKind.REFERENCE);
            c.dup().astore(decoration).with(i).astore(state).aload(decoration)
                .invokevirtual(type(SAVED+"MapDecoration"),"type",mt("()Lnet/minecraft/core/Holder;"))
                .aload(2).aload(3).aload(state).invokestatic(EVENTS,"onUpdateMapDecorationRenderState",
                    mt("(Lnet/minecraft/core/Holder;"+ref(DATA)+ref(MAP)+ref(DECOR)+")"+ref(DECOR)));
        });
    }
}
