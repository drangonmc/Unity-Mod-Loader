package mc.unity.bootstrap;

import java.io.IOException;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

/** Provide both 26.2 block render entry points after lighting and contextual models are installed. */
final class ForgeTessellation {
    private static final String RENDER="net/minecraft/client/renderer/", BLOCK=RENDER+"block/",
        MODEL=BLOCK+"dispatch/BlockStateModel", RENDERER=BLOCK+"ModelBlockRenderer",
        DATA="net/minecraftforge/client/model/data/ModelData",
        CONTEXT=ref(BLOCK+"BlockAndTintGetter")+ref("net/minecraft/core/BlockPos")+
            ref("net/minecraft/world/level/block/state/BlockState"),
        ORIGINAL="("+ref(BLOCK+"BlockQuadOutput")+"FFF"+CONTEXT+ref(MODEL)+"J)V",
        EXTENDED=ORIGINAL.replace("J)V","J"+ref(DATA)+")V");
    static void add(TransformPlan plan){
        plan.addBytes(RENDERER,TransformPlan.Stage.EXTENSIONS,48,"Forge model data","tesselateBlock overload",(cf,bytes)->{
            var reader=new ClassReader(bytes);
            var node=new ClassNode();
            reader.accept(node,ClassReader.EXPAND_FRAMES);
            var old=node.methods.stream().filter(m->m.name.equals("tesselateBlock") && m.desc.equals(ORIGINAL))
                .findFirst().orElseThrow();
            var extended=new MethodNode(ACC_PUBLIC,old.name,EXTENDED,null,null);
            old.accept(extended);
            node.methods.add(extended);
            // Two slots belong to the seed. Shift only the compiler temporaries after it.
            int data=11, collection=0, dispatch=0;
            for(var ins:extended.instructions.toArray()){
                if(ins instanceof VarInsnNode v && v.var>=data)v.var++;
                if(ins instanceof IincInsnNode inc && inc.var>=data)inc.var++;
                if(ins instanceof FrameNode frame){
                    int local=0,slot=0;
                    while(slot<data && local<frame.local.size()){
                        Object kind=frame.local.get(local++);
                        slot+=(kind.equals(LONG)||kind.equals(DOUBLE))?2:1;
                    }
                    while(slot++<data){frame.local.add(TOP);local++;}
                    frame.local.add(local,DATA);
                }
                if(ins instanceof MethodInsnNode i && i.name.equals("contextual") &&
                        i.owner.equals("mc/unity/client/ClientSurface")){
                    i.name="contextualWorld";
                    dispatch++;
                }
                if(ins instanceof MethodInsnNode i && i.owner.equals(MODEL) && i.name.equals("collectParts") &&
                        i.desc.equals("(Lnet/minecraft/util/RandomSource;Ljava/util/List;)V")){
                    extended.instructions.insertBefore(i,new VarInsnNode(ALOAD,data));
                    i.desc=i.desc.replace(")V",ref(DATA)+")V");
                    collection++;
                }
            }
            if(extended.localVariables!=null)for(var local:extended.localVariables)if(local.index>=data)local.index++;
            extended.maxLocals++;
            extended.maxStack++;
            if(collection!=1 || dispatch!=1)throw new IOException("Unexpected contextual model layout");
            // Leave the caller-facing invocation intact. Render backends wrap the vanilla
            // signature and can delegate here after preparing their own vertex consumer.
            var forward=new MethodNode(ACC_PUBLIC,old.name,ORIGINAL,null,null);
            forward.visitVarInsn(ALOAD,0);
            forward.visitVarInsn(ALOAD,1);
            for(int slot=2;slot<=4;slot++)forward.visitVarInsn(FLOAD,slot);
            for(int slot=5;slot<=8;slot++)forward.visitVarInsn(ALOAD,slot);
            forward.visitVarInsn(LLOAD,9);
            forward.visitVarInsn(ALOAD,8);
            for(int slot=5;slot<=7;slot++)forward.visitVarInsn(ALOAD,slot);
            forward.visitMethodInsn(INVOKESTATIC,"mc/unity/client/ClientSurface","modelData",
                "("+ref(MODEL)+CONTEXT+")"+ref(DATA),false);
            forward.visitMethodInsn(INVOKEVIRTUAL,RENDERER,"tesselateBlock",EXTENDED,false);
            forward.visitInsn(RETURN);
            node.methods.set(node.methods.indexOf(old),forward);
            return TransformPlan.emit(cf,reader,node);
        });
    }
}
