package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class PlatformEvents60 {
    static void add(TransformPlan plan,boolean client){
        var parsed=ClassDesc.of("com.mojang.brigadier.ParseResults");
        plan.add("net/minecraft/commands/Commands",193,"NeoForge command event","after original sender capture",(cf,model)->{
            int[] hits={0};
            boolean[] capturedSource={false};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("performCommand")
                    && m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,parsed,CD_String)),(b,e)->{
                b.with(e);
                if(capturedSource[0] && e instanceof StoreInstruction store && store.typeKind()==TypeKind.REFERENCE){
                    hits[0]++;
                    var execute=b.newLabel();
                    b.aload(1).aload(2).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.Commands60"),"before",
                        MethodTypeDesc.of(parsed,parsed,CD_String)).astore(1).aload(1).ifnonnull(execute).return_().labelBinding(execute);
                }
                if(e instanceof Instruction)capturedSource[0]=e instanceof TypeCheckInstruction check && check.opcode()==Opcode.CHECKCAST
                    && check.type().asInternalName().equals("net/minecraft/commands/CommandSourceStack");
            }));
            if(hits[0]!=1)throw new IOException("Changed command execution entry: "+hits[0]);
            return bytes;
        });
        if(!client)return;
        var atlas=ClassDesc.of("net.minecraft.client.renderer.texture.TextureAtlas");
        var map=ClassDesc.of("java.util.Map");
        var event=ClassDesc.of("net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent");
        plan.add("net/minecraft/client/renderer/texture/TextureAtlas",193,"NeoForge stitched texture atlas","completed upload",(cf,model)->{
            int[] hits={0};
            var upload=ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("upload") && m.methodTypeSymbol().equals(
                    MethodTypeDesc.of(CD_void,ClassDesc.of("net.minecraft.client.renderer.texture.SpriteLoader$Preparations"))),(b,e)->{
                if(e instanceof ReturnInstruction){
                    hits[0]++;
                    b.new_(event).dup().aload(0).invokespecial(event,"<init>",MethodTypeDesc.of(CD_void,atlas))
                        .invokestatic(ClassDesc.of("mc.unity.runtime.Platforms"),"clientModEvent",
                            MethodTypeDesc.of(CD_void,ClassDesc.of("net.neoforged.bus.api.Event")));
                }
                b.with(e);
            });
            var bytes=cf.transformClass(model,upload.andThen(ClassTransform.endHandler(b->b.withMethodBody("getTextures",MethodTypeDesc.of(map),
                ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(atlas,"texturesByName",map).invokestatic(ClassDesc.of("java.util.Collections"),
                    "unmodifiableMap",MethodTypeDesc.of(map,map)).areturn()))));
            if(hits[0]!=1)throw new IOException("Changed atlas upload exit");
            return bytes;
        });
    }
}
