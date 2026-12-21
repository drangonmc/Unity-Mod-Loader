package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class SocialPatches {
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.SocialHooks");
    private static final String GAME="net/minecraft/server/network/ServerGamePacketListenerImpl",PLAYER="net/minecraft/server/level/ServerPlayer";
    private static final String P="L"+PLAYER+";",TRANS="Lnet/minecraft/world/level/portal/TeleportTransition;";
    private static MethodTypeDesc sig(String desc){return MethodTypeDesc.ofDescriptor(desc);}
    interface Patch {void emit(CodeBuilder b,InvokeInstruction call);}
    private static void invoke(TransformPlan plan,String owner,String method,String target,String called,String descriptor,Patch patch){
        invoke(plan,owner,MethodTarget.named(method),target,called,descriptor,patch);
    }
    private static void invoke(TransformPlan plan,String owner,MethodTarget targetMethod,String target,String called,String descriptor,Patch patch){
        plan.add(owner,TransformPlan.Stage.PLUGIN_API, 20,"Unity player events",targetMethod.origin()+"."+targetMethod.description(),(cf,model)->{
            String method=targetMethod.resolve(model);
            int[] hits={0};
            var data=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(method),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(target) && i.name().equalsString(called) && i.type().equalsString(descriptor)){
                    hits[0]++;patch.emit(b,i);
                }else b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Expected one "+owner+"."+method+" call to "+called+", found "+hits[0]);return data;
        });
    }
    static void add(TransformPlan plan){
        var suggestionPacket="Lnet/minecraft/network/protocol/game/ServerboundCommandSuggestionPacket;";
        invoke(plan,GAME,"handleCustomCommandSuggestions","net/minecraft/network/protocol/PacketUtils","ensureRunningOnSameThread",
            "(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            (code,call)->{var vanilla=code.newLabel();code.with(call).aload(0).aload(1).invokestatic(HOOK,"suggestions",sig("(L"+GAME+";"+suggestionPacket+")Z")).ifeq(vanilla).return_().labelBinding(vanilla);});
        String commands="net/minecraft/commands/Commands";
        String rootNode="Lcom/mojang/brigadier/tree/RootCommandNode;", inspector="Lnet/minecraft/network/protocol/game/ClientboundCommandsPacket$NodeInspector;";
        invoke(plan,commands,"sendCommands",commands,"fillUsableCommands",
            "(Lcom/mojang/brigadier/tree/CommandNode;Lcom/mojang/brigadier/tree/CommandNode;Ljava/lang/Object;Ljava/util/Map;)V",
            (code,call)->{
                int map=code.allocateLocal(TypeKind.REFERENCE),source=code.allocateLocal(TypeKind.REFERENCE),root=code.allocateLocal(TypeKind.REFERENCE);
                var vanilla=code.newLabel();
                code.astore(map).astore(source).dup().astore(root).aload(source).aload(map).with(call)
                    .aload(1).aload(root).checkcast(ClassDesc.ofDescriptor(rootNode)).getstatic(ClassDesc.ofInternalName(commands),"COMMAND_NODE_INSPECTOR",ClassDesc.ofDescriptor(inspector))
                    .invokestatic(HOOK,"commandTree",sig("("+P+rootNode+inspector+")Z")).ifeq(vanilla).return_().labelBinding(vanilla);
            });
        String consoleDescriptor="(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;)V";
        for(boolean remote:List.of(false,true)){
            var target=remote?MethodTarget.callback("runCommand","performPrefixedCommand"):MethodTarget.named("handleConsoleInputs");
            invoke(plan,"net/minecraft/server/dedicated/DedicatedServer",target,"net/minecraft/commands/Commands",
                "performPrefixedCommand",consoleDescriptor,(code,call)->{
                    var allowed=code.newLabel();var next=code.newLabel();
                    int command=code.allocateLocal(TypeKind.REFERENCE);
                    code.astore(command).dup().aload(command).loadConstant(remote?1:0)
                        .invokestatic(HOOK,"consoleCommand",sig("(Lnet/minecraft/commands/CommandSourceStack;Ljava/lang/String;Z)Ljava/lang/String;"))
                        .dup().ifnonnull(allowed).pop().pop2().goto_(next).labelBinding(allowed).with(call).labelBinding(next);
                });
        }
        plan.add(PLAYER,TransformPlan.Stage.PLUGIN_API, 20,"Unity player events","completed world change",(cf,model)->{
            var serverLevel=ClassDesc.of("net.minecraft.server.level.ServerLevel");
            int[] exits={0};
            byte[] bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("teleport") &&
                    m.methodType().equalsString("(Lnet/minecraft/world/level/portal/TeleportTransition;)"+P),new CodeTransform(){
                int previous;
                public void atStart(CodeBuilder code){
                    previous=code.allocateLocal(TypeKind.REFERENCE);
                    code.aload(0).invokevirtual(ClassDesc.ofInternalName(PLAYER),"level",MethodTypeDesc.of(serverLevel)).astore(previous);
                }
                public void accept(CodeBuilder code,CodeElement el){
                    if(el instanceof ReturnInstruction){
                        code.dup().aload(previous).invokestatic(HOOK,"worldChanged",sig("("+P+"Lnet/minecraft/server/level/ServerLevel;)V"));
                        exits[0]++;
                    }
                    code.with(el);
                }
            }));
            if(exits[0]<3)throw new IOException("Missing ServerPlayer teleport exits: "+exits[0]);return bytes;
        });
        String list="net/minecraft/server/players/PlayerList";
        String args="(Lnet/minecraft/network/chat/PlayerChatMessage;"+P+"Lnet/minecraft/network/chat/ChatType$Bound;)V";
        invoke(plan,GAME,"broadcastChatMessage",list,"broadcastChatMessage",args,(b,i)->
            b.invokestatic(HOOK,"chat",sig("(L"+list+";"+args.substring(1))));
        for(var name:List.of("performSignedChatCommand","performUnsignedChatCommand")){
            var command="net/minecraft/commands/Commands";var desc="(Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;)V";
            invoke(plan,GAME,name,command,"performCommand",desc,(b,i)->b.aload(0).getfield(ClassDesc.ofInternalName(GAME),"player",ClassDesc.ofInternalName(PLAYER))
                .invokestatic(HOOK,"command",sig("(L"+command+";Lcom/mojang/brigadier/ParseResults;Ljava/lang/String;"+P+")V")));
        }
        String td="(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FFZ)Z";
        invoke(plan,"net/minecraft/server/commands/TeleportCommand","performTeleport","net/minecraft/world/entity/Entity","teleportTo",td,(b,i)->
            b.ldc("COMMAND").invokestatic(HOOK,"teleportTo",sig("(Lnet/minecraft/world/entity/Entity;"+td.substring(1,td.length()-2)+"Ljava/lang/String;)Z")));
        invoke(plan,PLAYER,"teleportTo",GAME,"teleport","(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V",
            (b,call)->b.aload(0).invokestatic(HOOK,"directTeleport",sig("(L"+GAME+";Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;"+P+")V")));
        for(String where:List.of("handleTeleportToEntityPacket","setCamera")){
            invoke(plan,where.equals("setCamera")?PLAYER:GAME,where,PLAYER,"teleportTo",td,(b,i)->
                b.ldc("SPECTATE").invokestatic(HOOK,"teleportTo",sig("(Lnet/minecraft/world/entity/Entity;"+td.substring(1,td.length()-2)+"Ljava/lang/String;)Z")));
        }
        String pearl="net/minecraft/world/entity/projectile/throwableitemprojectile/ThrownEnderpearl";
        invoke(plan,pearl,"onHit",PLAYER,"teleport","("+TRANS+")"+P,(b,i)->b.ldc("ENDER_PEARL").invokestatic(HOOK,"withCause",sig("("+P+TRANS+"Ljava/lang/String;)"+P)));
        String entity="net/minecraft/world/entity/Entity";
        invoke(plan,entity,"handlePortal",entity,"teleport","("+TRANS+")L"+entity+";",(b,i)->b.invokestatic(HOOK,"portal",sig("(L"+entity+";"+TRANS+")L"+entity+";")));
        invoke(plan,"net/minecraft/world/item/consume_effects/TeleportRandomlyConsumeEffect","apply","net/minecraft/world/entity/LivingEntity","randomTeleport","(DDDZ)Z",
            (b,i)->{var proceed=b.newLabel();b.invokestatic(HOOK,"random",sig("(Lnet/minecraft/world/entity/LivingEntity;DDDZ)I")).dup().ifge(proceed).pop().iconst_0().ireturn().labelBinding(proceed);});
        plan.add(PLAYER,TransformPlan.Stage.PLUGIN_API, 20,"Unity player events","teleport transition",(cf,model)->{
            int[] hits={0};var data=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("teleport") && m.methodType().equalsString("("+TRANS+")"+P),new CodeTransform(){
                public void atStart(CodeBuilder b){hits[0]++;var valid=b.newLabel();b.aload(0).aload(1).invokestatic(HOOK,"teleport",sig("("+P+TRANS+")"+TRANS))
                    .astore(1).aload(1).ifnonnull(valid).aconst_null().areturn().labelBinding(valid);}
                public void accept(CodeBuilder b,CodeElement e){b.with(e);}
            }));if(hits[0]!=1)throw new IOException("Missing player teleport transition");return data;
        });
        plan.add(GAME,TransformPlan.Stage.PLUGIN_API, 20,"Unity player events","accepted movement",(cf,model)->{
            var m=model.methods().stream().filter(v->v.methodName().equalsString("handleMovePlayer")).findFirst().orElseThrow();
            var slots=new HashMap<String,Integer>();
            for(var e:m.code().orElseThrow().elementList())if(e instanceof LocalVariable v && v.type().equalsString("D"))
                slots.put(v.name().stringValue(),v.slot());
            if(!slots.keySet().containsAll(List.of("startX","startY","startZ")))throw new IOException("Missing original player coordinates");
            int[] hits={0,0};var data=cf.transformClass(model,ClassTransform.transformingMethodBodies(v->v.methodName().equalsString("handleMovePlayer"),new CodeTransform(){
                int yaw,pitch;
                public void atStart(CodeBuilder b){yaw=b.allocateLocal(TypeKind.FLOAT);pitch=b.allocateLocal(TypeKind.FLOAT);}
                public void accept(CodeBuilder b,CodeElement e){
                    if(e instanceof InvokeInstruction check && check.name().equalsString("ensureRunningOnSameThread")){hits[1]++;b.with(e);
                    var game=ClassDesc.ofInternalName(GAME);var player=ClassDesc.ofInternalName(PLAYER);
                    b.aload(0).getfield(game,"player",player).invokevirtual(player,"getYRot",sig("()F")).fstore(yaw)
                     .aload(0).getfield(game,"player",player).invokevirtual(player,"getXRot",sig("()F")).fstore(pitch);return;}
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(PLAYER) && i.name().equalsString("absSnapTo") && i.type().equalsString("(DDDFF)V") && ++hits[0]==2){
                    var ok=b.newLabel();b.dload(slots.get("startX")).dload(slots.get("startY")).dload(slots.get("startZ"))
                        .fload(yaw).fload(pitch).invokestatic(HOOK,"move",sig("("+P+"DDDFFDDDFF)Z")).ifne(ok).return_().labelBinding(ok);
                }else b.with(e);
            }}));if(hits[0]!=2 || hits[1]!=1)throw new IOException("Unexpected accepted movement anchors "+hits[0]);return data;
        });
    }
}
