package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class PluginLoginPatches {
    static void add(TransformPlan plan) {
        String login="net/minecraft/server/network/ServerLoginPacketListenerImpl";
        var self=ClassDesc.ofInternalName(login);
        var conn=ClassDesc.of("net.minecraft.network.Connection");
        var future=ClassDesc.of("mc.unity.runtime.ServerHooks$LoginGate");
        var server=ClassDesc.of("net.minecraft.server.MinecraftServer");
        var listener=ClassDesc.of("mc.unity.core.LoginSync$Resume");
        var profile=ClassDesc.of("com.mojang.authlib.GameProfile");
        var player=ClassDesc.of("net.minecraft.server.level.ServerPlayer");
        var hook=ClassDesc.of("mc.unity.runtime.ServerHooks");
        String handshake="net/minecraft/server/network/ServerHandshakePacketListenerImpl";
        var packet=ClassDesc.of("net.minecraft.network.protocol.handshake.ClientIntentionPacket");
        plan.add(handshake,TransformPlan.Stage.CONNECTION,13,"Bukkit connection","requested hostname",(cf,m)->{
            int[] hits={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("handleIntention") && method.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,packet)),
                new CodeTransform(){
                    public void atStart(CodeBuilder c){
                        hits[0]++;
                        c.aload(0).getfield(ClassDesc.ofInternalName(handshake),"connection",conn).aload(1)
                            .invokestatic(hook,"handshakeHost",MethodTypeDesc.of(CD_void,conn,packet));
                    }
                    public void accept(CodeBuilder c,CodeElement e){c.with(e);}
                }));
            if(hits[0]!=1)throw new java.io.IOException("Changed handshake host anchor");
            return bytes;
        });
        // atStart is LIFO: installing pre-login first lets the registry gate execute first.
        plan.add("net/minecraft/network/Connection",TransformPlan.Stage.CONNECTION, 21,"Bukkit connection","disconnect cleanup",(cf,m)->{
            int[] hits={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("handleDisconnection") && method.methodType().equalsString("()V"),
                (c,e)->{if(e instanceof ReturnInstruction){hits[0]++;c.aload(0).invokestatic(hook,"pluginDisconnected",MethodTypeDesc.of(CD_void,conn));}c.with(e);}));
            if(hits[0]==0)throw new IllegalStateException("Missing disconnect anchor");return bytes;
        });
        plan.add(login,TransformPlan.Stage.CONNECTION,14,"Bukkit connection","asynchronous pre-login", (cf,m)->{
            int[] hits={0};
            var out=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("verifyLoginAndFinishConnectionSetup") && method.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,profile)),
                new CodeTransform(){
                    public void atStart(CodeBuilder c){hits[0]++;
                        var pending=c.newLabel();var allow=c.newLabel();
                        c.aload(0).getfield(self,"unityPreLogin",future).ifnonnull(pending)
                            .aload(0).aload(0).getfield(self,"connection",conn).aload(1)
                            .invokestatic(hook,"beginPluginLogin",MethodTypeDesc.of(future,conn,profile)).putfield(self,"unityPreLogin",future)
                            .labelBinding(pending).aload(0).getfield(self,"unityPreLogin",future).aload(0).getfield(self,"connection",conn)
                            .aload(0).getfield(self,"server",server).aload(0)
                            .invokestatic(hook,"allowPluginLogin",MethodTypeDesc.of(CD_boolean,future,conn,server,listener)).ifne(allow).return_().labelBinding(allow)
                            .aload(0).getfield(self,"unityPreLogin",future).invokevirtual(future,"profile",MethodTypeDesc.of(profile))
                            .astore(1).aload(0).aload(1).putfield(self,"authenticatedProfile",profile);
                    }
                    public void accept(CodeBuilder c,CodeElement e){c.with(e);}
                }).andThen(ClassTransform.endHandler(b->b.withField("unityPreLogin",future,ClassFile.ACC_PRIVATE))));
            if(hits[0]!=1)throw new java.io.IOException("Unexpected pre-login anchor");return out;
        });
        plan.add("net/minecraft/server/players/PlayerList",TransformPlan.Stage.EXTENSIONS, 19,"Bukkit connection","login before placement",(cf,m)->{
            int[] hits={0};var out=cf.transformClass(m,ClassTransform.transformingMethodBodies(
                method->method.methodName().equalsString("placeNewPlayer") && method.methodTypeSymbol().parameterList().equals(
                    java.util.List.of(conn,player,ClassDesc.of("net.minecraft.server.network.CommonListenerCookie"))),new CodeTransform(){
                    public void atStart(CodeBuilder c){hits[0]++;var ok=c.newLabel();c.aload(1).aload(2)
                        .invokestatic(hook,"allowPluginPlacement",MethodTypeDesc.of(CD_boolean,conn,player)).ifne(ok).return_().labelBinding(ok);}
                    public void accept(CodeBuilder c,CodeElement e){c.with(e);}
                }));
            if(hits[0]!=1)throw new java.io.IOException("Unexpected player placement anchor");return out;
        });
    }
}
