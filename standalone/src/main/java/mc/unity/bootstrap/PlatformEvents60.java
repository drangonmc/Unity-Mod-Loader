package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class PlatformEvents60 {
    static void add(TransformPlan plan,boolean client){
        var server=ClassDesc.of("net.minecraft.server.MinecraftServer");
        plan.add("net/minecraft/server/MinecraftServer",TransformPlan.Stage.EXTENSIONS, 44,"CraftBukkit server access","static server lookup",(cf,model)->
            cf.transformClass(model,ClassTransform.endHandler(b->b.withMethodBody("getServer",MethodTypeDesc.of(server),
                ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC,c->c.invokestatic(ClassDesc.of("mc.unity.runtime.ServerHooks"),"currentServer",MethodTypeDesc.of(server)).areturn()))));
        var parsed=ClassDesc.of("com.mojang.brigadier.ParseResults");
        plan.add("net/minecraft/commands/Commands",TransformPlan.Stage.EXTENSIONS, 43,"NeoForge command event","after original sender capture",(cf,model)->{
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
        var mob=ClassDesc.of("net.minecraft.world.entity.Mob");
        plan.add("net/minecraft/world/entity/Mob",TransformPlan.Stage.EXTENSIONS, 44,"Entity conversion","successful conversion result",(cf,model)->{
            int[] hits={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("convertTo") &&
                m.methodTypeSymbol().parameterCount()==4 && m.methodType().stringValue().contains("ConversionParams$AfterConversion;"),(b,e)->{
                if(e instanceof ReturnInstruction){
                    hits[0]++;b.dup().aload(0).invokestatic(ClassDesc.of("mc.unity.core.Events"),"converted",MethodTypeDesc.of(CD_void,mob,mob));
                }
                b.with(e);
            }));
            if(hits[0]!=3)throw new IOException("Changed conversion result paths");
            return result;
        });
        if(!client)return;
        plan.add("net/minecraft/client/Minecraft",TransformPlan.Stage.EXTENSIONS, 44,"Game shutdown","physical client stopping",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("stop") && m.methodType().equalsString("()V"),new CodeTransform(){
                public void atStart(CodeBuilder b){
                    hits[0]++;var done=b.newLabel();
                    b.aload(0).invokevirtual(ClassDesc.of("net.minecraft.client.Minecraft"),"isRunning",MethodTypeDesc.of(CD_boolean)).ifeq(done)
                        .invokestatic(ClassDesc.of("mc.unity.core.Events"),"gameShutdown",MethodTypeDesc.of(CD_void)).labelBinding(done);
                }
                public void accept(CodeBuilder b,CodeElement e){b.with(e);}
            }));
            if(hits[0]!=1)throw new IOException("Changed client stop method");
            return bytes;
        });
        var atlas=ClassDesc.of("net.minecraft.client.renderer.texture.TextureAtlas");
        var map=ClassDesc.of("java.util.Map");
        var event=ClassDesc.of("net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent");
        plan.add("net/minecraft/client/renderer/texture/TextureAtlas",TransformPlan.Stage.EXTENSIONS, 43,"NeoForge stitched texture atlas","completed upload",(cf,model)->{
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
