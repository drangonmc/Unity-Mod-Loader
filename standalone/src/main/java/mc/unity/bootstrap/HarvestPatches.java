package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import static java.lang.constant.ConstantDescs.*;

/** Preserve original injection targets while mods apply their ordinary break-event mixins. */
final class HarvestPatches {
    private static final String BLOCK="net/minecraft/world/level/block/Block";
    private static final String MINING="mc/unity/adapter/common/Mining";
    private static ClassDesc mc(String name){return ClassDesc.of("net.minecraft."+name);}
    static byte[] afterMixins(byte[] bytes) throws IOException {
        var reader=new ClassReader(bytes);var node=new ClassNode();reader.accept(node,0);
        String desc="(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;";
        var local=new java.util.HashMap<String,MethodNode>();
        for(var method:node.methods)local.put(method.name+method.desc,method);
        var queue=new java.util.ArrayDeque<String>();
        queue.add("destroyBlock(Lnet/minecraft/core/BlockPos;)Z");
        var visited=new java.util.HashSet<String>();int hits=0;
        while(!queue.isEmpty()){
            String key=queue.removeFirst();if(!visited.add(key))continue;
            var method=local.get(key);if(method==null)continue;
            for(var ins:method.instructions.toArray()){
                if(ins instanceof MethodInsnNode call){
                    if(call.owner.equals(node.name))queue.add(call.name+call.desc);
                    if(call.getOpcode()==Opcodes.INVOKEVIRTUAL && call.owner.equals(BLOCK) && call.name.equals("playerWillDestroy") && call.desc.equals(desc)){
                        method.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,MINING,"willDestroy","(L"+BLOCK+";"+desc.substring(1),false));hits++;
                    }
                }else if(ins instanceof InvokeDynamicInsnNode indy){
                    for(var arg:indy.bsmArgs)if(arg instanceof org.objectweb.asm.Handle handle && handle.getOwner().equals(node.name))
                        queue.add(handle.getName()+handle.getDesc());
                }
            }
        }
        if(hits==0){System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"No vanilla playerWillDestroy invocation remains in "+node.name+" after mixins; preserving transformed behavior. Traced "+visited);return bytes;}
        var writer=new ClassWriter(reader,0);node.accept(writer);return writer.toByteArray();
    }
    static void add(TransformPlan plan) {
        ClassDesc block=mc("world.level.block.state.BlockState"),pos=mc("core.BlockPos"),server=mc("server.level.ServerLevel");
        ClassDesc stack=mc("world.item.ItemStack"),be=mc("world.level.block.entity.BlockEntity"),entity=mc("world.entity.Entity");
        ClassDesc random=mc("util.RandomSource"),access=mc("world.level.LevelAccessor"),lookup=mc("world.level.LevelReader");
        var xp=mc("world.level.block.UnityBlockExperience");
        for(var type:List.of("DropExperienceBlock","RedStoneOreBlock","SculkCatalystBlock","SculkSensorBlock","SculkShriekerBlock","SpawnerBlock")){
            plan.add("net/minecraft/world/level/block/"+type,TransformPlan.Stage.EXTENSIONS, 46,"Experience","registry block overrides",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
                b.withMethodBody("getExpDrop",MethodTypeDesc.of(CD_int,block,lookup,random,pos,CD_int,CD_int),ClassFile.ACC_PUBLIC,
                    c->c.aload(1).aload(3).iload(6).invokestatic(xp,"vanilla",MethodTypeDesc.of(CD_int,block,random,CD_int)).ireturn());
                b.withMethodBody("getExpDrop",MethodTypeDesc.of(CD_int,block,access,pos,be,entity,stack),ClassFile.ACC_PUBLIC,
                    c->c.aload(1).aload(2).invokestatic(xp,"neoVanilla",MethodTypeDesc.of(CD_int,block,access)).ireturn());
            })));
        }
        plan.add(BLOCK,TransformPlan.Stage.EXTENSIONS, 46,"Experience","block drops with original tool and entity",(cf,m)->{
            int[] hits={0,0,0};
            var out=cf.transformClass(m,(b,e)->{
                if(!(e instanceof MethodModel md) || !md.methodName().equalsString("dropResources")){b.with(e);return;}
                int arity=md.methodTypeSymbol().parameterCount();
                b.transformMethod(md,MethodTransform.transformingCode((c,ins)->{
                    if(ins instanceof InvokeInstruction call && call.name().equalsString("spawnAfterBreak") && call.typeSymbol().equals(MethodTypeDesc.of(CD_void,server,pos,stack,CD_boolean))){
                        if(arity==3){c.aconst_null().aconst_null();hits[0]++;}
                        else if(arity==4){c.aload(3).aconst_null();hits[1]++;}
                        else if(arity==6){c.aload(3).aload(4);hits[2]++;}
                        else throw new IllegalStateException("Unexpected dropResources descriptor "+md.methodType());
                        c.invokestatic(xp,"afterBreak",MethodTypeDesc.of(CD_void,block,server,pos,stack,CD_boolean,be,entity));
                    }else c.with(ins);
                }));
            });
            if(!java.util.Arrays.equals(hits,new int[]{1,1,1}))throw new IOException("Changed dropResources anchors "+java.util.Arrays.toString(hits));
            return out;
        });
    }
}
