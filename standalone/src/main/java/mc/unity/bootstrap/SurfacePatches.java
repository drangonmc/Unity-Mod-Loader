package mc.unity.bootstrap;

import java.io.IOException;
import java.util.function.Consumer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Coordinate-aware light queries and holder-aware enchantment checks for Minecraft 26.2. */
final class SurfacePatches {
    private static final String HOOK="mc/unity/adapter/common/SurfaceQueries", WORLD="net/minecraft/world/level/";
    private static final String STATE="L"+WORLD+"block/state/BlockState;", GETTER="L"+WORLD+"BlockGetter;", POS="Lnet/minecraft/core/BlockPos;";
    private static final String LIGHT="("+STATE+GETTER+POS+")I", DIFFERENT="("+GETTER+POS+STATE+STATE+")Z";
    private static final String ENGINE=WORLD+"lighting/LightEngine", CHUNKS=WORLD+"chunk/LightChunkGetter";
    private static int slot(MethodNode m,String name) {
        return m.localVariables.stream().filter(v->v.name.equals(name)).mapToInt(v->v.index).distinct().reduce((a,b)->{throw new IllegalStateException("Ambiguous "+name);}).orElseThrow();
    }
    private static MethodInsnNode hook(String method,String desc){return new MethodInsnNode(INVOKESTATIC,HOOK,method,desc,false);}
    private static void patch(TransformPlan plan,String owner,String label,Consumer<ClassNode> change){
        plan.addBytes(owner,197,"Platform surface API",label,(cf,bytes)->{
            var reader=new ClassReader(bytes);var node=new ClassNode();reader.accept(node,0);
            change.accept(node);var out=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);node.accept(out);return out.toByteArray();
        });
    }
    private static void expect(int hits,int count,String where){if(hits!=count)throw new IllegalStateException("Changed "+where+" anchors: "+hits);}
    static void add(TransformPlan plan,boolean client){
        // Fabric and NeoForge declare identical appearance defaults. A concrete method keeps ordinary
        // invokevirtual selection, including a mod subclass's override, unchanged on both platforms.
        String block=WORLD+"block/Block",state=WORLD+"block/state/BlockState";
        String tail="L"+WORLD+"BlockAndLightGetter;"+POS+"Lnet/minecraft/core/Direction;"+STATE+POS;
        String appearance="("+STATE+tail+")"+STATE;
        patch(plan,block,"shared block appearance",n->{
            var m=new MethodNode(ACC_PUBLIC,"getAppearance",appearance,null,null);
            m.visitVarInsn(ALOAD,1);m.visitInsn(ARETURN);n.methods.add(m);
        });
        patch(plan,state,"shared state appearance",n->{
            var m=new MethodNode(ACC_PUBLIC,"getAppearance","("+tail+")"+STATE,null,null);
            m.visitVarInsn(ALOAD,0);m.visitMethodInsn(INVOKEVIRTUAL,state,"getBlock","()L"+block+";",false);
            for(int i=0;i<=5;i++)m.visitVarInsn(ALOAD,i);
            m.visitMethodInsn(INVOKEVIRTUAL,block,"getAppearance",appearance,false);m.visitInsn(ARETURN);n.methods.add(m);
        });
        light(plan,WORLD+"BlockGetter",false);
        light(plan,WORLD+"lighting/BlockLightEngine",true);
        if(client){
            light(plan,"net/minecraft/util/LightCoordsUtil",false);
            light(plan,"net/minecraft/client/renderer/block/ModelBlockRenderer",false);
        }
        patch(plan,WORLD+"chunk/ChunkAccess","emissive block discovery",n->{
            int hits=0;
            for(var m:n.methods)if(m.name.equals("findBlockLightSources")){
                for(var ins:m.instructions.toArray())if(ins instanceof MethodInsnNode call && call.name.equals("findBlocks")){
                    var args=new InsnList();args.add(new InsnNode(SWAP));args.add(new InsnNode(POP));m.instructions.insertBefore(ins,args);
                    m.instructions.set(ins,hook("sources","(L"+n.name+";Ljava/util/function/BiConsumer;)V"));hits++;
                }
            }
            expect(hits,1,n.name);
        });
        patch(plan,ENGINE,"contextual light changes",n->{
            var fallback=n.methods.stream().filter(m->m.name.equals("hasDifferentLightProperties") && m.desc.equals("("+STATE+STATE+")Z")).findFirst().orElseThrow();
            fallback.instructions.clear();fallback.tryCatchBlocks.clear();if(fallback.localVariables!=null)fallback.localVariables.clear();
            fallback.visitFieldInsn(GETSTATIC,WORLD+"EmptyBlockGetter","INSTANCE","L"+WORLD+"EmptyBlockGetter;");
            fallback.visitFieldInsn(GETSTATIC,"net/minecraft/core/BlockPos","ZERO",POS);
            fallback.visitVarInsn(ALOAD,0);fallback.visitVarInsn(ALOAD,1);
            fallback.visitMethodInsn(INVOKESTATIC,HOOK,"different",DIFFERENT,false);fallback.visitInsn(IRETURN);
            var method=new MethodNode(ACC_PUBLIC|ACC_STATIC,"hasDifferentLightProperties",DIFFERENT,null,null);
            for(int i=0;i<4;i++)method.visitVarInsn(ALOAD,i);
            method.visitMethodInsn(INVOKESTATIC,HOOK,"different",DIFFERENT,false);method.visitInsn(IRETURN);n.methods.add(method);
        });
        for(String type:new String[]{"LevelChunk","ProtoChunk"})patch(plan,WORLD+"chunk/"+type,"block light invalidation",n->{
            int hits=0;
            for(var m:n.methods)for(var ins:m.instructions.toArray())if(ins instanceof MethodInsnNode call && call.owner.equals(ENGINE) && call.name.equals("hasDifferentLightProperties") && call.desc.equals("("+STATE+STATE+")Z")){
                var args=new InsnList();args.add(new VarInsnNode(ALOAD,0));args.add(new VarInsnNode(ALOAD,slot(m,"pos")));args.add(new InsnNode(DUP2_X2));args.add(new InsnNode(POP2));
                m.instructions.insertBefore(ins,args);call.desc=DIFFERENT;hits++;
            }
            expect(hits,1,n.name);
        });
        for(String target:new String[]{"net/minecraft/server/commands/EnchantCommand","net/minecraft/world/inventory/AnvilMenu",WORLD+"storage/loot/functions/EnchantRandomlyFunction"})
            patch(plan,target,"enchantment item support",n->{
                int hits=0;
                for(var m:n.methods)for(var ins:m.instructions.toArray())if(ins instanceof MethodInsnNode call && call.name.equals("canEnchant") && call.owner.equals("net/minecraft/world/item/enchantment/Enchantment")){
                    if(n.name.endsWith("AnvilMenu")){
                        boolean field=false,patched=false;
                        int instructions=0;
                        for(var next=ins.getNext();next!=null && instructions<16;next=next.getNext()){
                            if(next.getOpcode()>=0)instructions++;
                            if(next instanceof FieldInsnNode f && f.name.equals("ENCHANTED_BOOK"))field=true;
                            if(field && next instanceof MethodInsnNode is && is.name.equals("is") && is.owner.equals("net/minecraft/world/item/ItemStack")){
                                m.instructions.insert(next,hook("legacyBookBypass","(Z)Z"));patched=true;break;
                            }
                        }
                        if(!patched)throw new IllegalStateException("Changed anvil enchanted-book exception");
                    }
                    int item=m.maxLocals++;
                    var before=new InsnList();before.add(new InsnNode(DUP));before.add(new VarInsnNode(ASTORE,item));m.instructions.insertBefore(ins,before);
                    var after=new InsnList();after.add(new VarInsnNode(ALOAD,item));after.add(new VarInsnNode(ALOAD,slot(m,n.name.endsWith("EnchantRandomlyFunction")?"candidate":"enchantmentHolder")));
                    after.add(hook("supports","(ZLnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/Holder;)Z"));m.instructions.insert(ins,after);hits++;
                }
                expect(hits,1,n.name);
            });
    }
    private static void light(TransformPlan plan,String type,boolean engine){
        patch(plan,type,"block light emission",n->{
            int hits=0;
            for(var m:n.methods)for(var ins:m.instructions.toArray())if(ins instanceof MethodInsnNode call && call.owner.equals(WORLD+"block/state/BlockState") && call.name.equals("getLightEmission") && call.desc.equals("()I")){
                var args=new InsnList();MethodInsnNode next;
                if(engine){
                    args.add(new VarInsnNode(ALOAD,0));args.add(new FieldInsnNode(GETFIELD,ENGINE,"chunkSource","L"+CHUNKS+";"));
                    if(m.desc.startsWith("(J")){
                        args.add(new VarInsnNode(LLOAD,1));next=hook("lightAt","("+STATE+"L"+CHUNKS+";J)I");
                    }else{
                        args.add(new MethodInsnNode(INVOKEINTERFACE,CHUNKS,"getLevel","()"+GETTER,true));
                        args.add(new VarInsnNode(ALOAD,1));next=hook("light",LIGHT);
                    }
                }else{
                    args.add(new VarInsnNode(ALOAD,type.endsWith("BlockGetter")?0:slot(m,"level")));
                    args.add(new VarInsnNode(ALOAD,type.endsWith("BlockGetter")?1:slot(m,"pos")));next=hook("light",LIGHT);
                }
                m.instructions.insertBefore(ins,args);m.instructions.set(ins,next);hits++;
            }
            expect(hits,engine?2:1,n.name);
        });
    }
}
