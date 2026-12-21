package mc.unity.bootstrap;
import java.io.IOException;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
final class RenderStagePatches {
    private static final String LEVEL="net/minecraft/client/renderer/LevelRenderer", HOOK="mc/unity/client/RenderStages";
    static void add(TransformPlan plan){
        plan.addBytes(LEVEL,184,"NeoForge rendering","world render passes",(cf,data)->{
            var reader=new ClassReader(data);var n=new ClassNode();reader.accept(n,0);
            n.interfaces.add(HOOK+"$Frame");n.fields.add(new FieldNode(ACC_PRIVATE,"unityFrameView","Lorg/joml/Matrix4fc;",null,null));
            var f=new MethodNode(ACC_PUBLIC,"unityView","()Lorg/joml/Matrix4fc;",null,null);n.methods.add(f);
            f.visitVarInsn(ALOAD,0);f.visitFieldInsn(GETFIELD,LEVEL,"unityFrameView","Lorg/joml/Matrix4fc;");f.visitInsn(ARETURN);
            var type="Lnet/minecraft/client/renderer/state/level/LevelRenderState;";
            var r=new MethodNode(ACC_PUBLIC,"unityFrame","()"+type,null,null);n.methods.add(r);
            r.visitVarInsn(ALOAD,0);r.visitFieldInsn(GETFIELD,LEVEL,"levelRenderState",type);r.visitInsn(ARETURN);
            int[] hits=new int[8];
            for(var m:n.methods){
                if(m.name.equals("render")&&m.desc.contains("Lorg/joml/Matrix4fc;")){
                    int slot=1;for(var arg:Type.getArgumentTypes(m.desc)){if(arg.getDescriptor().equals("Lorg/joml/Matrix4fc;"))break;slot+=arg.getSize();}
                    var init=new InsnList();init.add(new VarInsnNode(ALOAD,0));init.add(new VarInsnNode(ALOAD,slot));init.add(new FieldInsnNode(PUTFIELD,LEVEL,"unityFrameView","Lorg/joml/Matrix4fc;"));m.instructions.insert(init);hits[7]++;
                }
                boolean sky=false;int layer=-1;
                for(var x:m.instructions.toArray()){
                    int stage=-1;
                    if(x instanceof FieldInsnNode field && field.owner.endsWith("/ChunkSectionLayerGroup"))layer=switch(field.name){case "OPAQUE"->1;case "TRANSLUCENT"->4;default->-1;};
                    if(x instanceof MethodInsnNode call){
                        if(call.owner.endsWith("/SkyRenderer") && call.name.equals("renderSkyDisc"))sky=true;
                        if(call.owner.endsWith("/ChunkSectionsToRender")&&call.name.equals("renderGroup"))stage=layer;
                        if(call.owner.endsWith("/FeatureRenderDispatcher$PreparedFrame"))stage=switch(call.name){case "executeSolid"->2;case "executeTranslucent"->3;case "executeTranslucentAfterTerrain"->5;default->stage;};
                        if(call.owner.endsWith("/WeatherEffectRenderer")&&call.name.equals("render"))stage=6;
                    }
                    if(stage>=0){m.instructions.insert(x,post(stage));hits[stage]++;}
                }
                if(sky)for(var x:m.instructions.toArray())if(x.getOpcode()==RETURN){m.instructions.insertBefore(x,post(0));hits[0]++;}
            }
            if(!Arrays.equals(hits,new int[]{2,1,1,1,1,1,1,1}))throw new IOException("Changed world render stages "+Arrays.toString(hits));
            var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);n.accept(writer);return writer.toByteArray();
        });
        plan.addBytes("net/minecraft/client/renderer/GameRenderer",184,"NeoForge rendering","after level",(cf,data)->{
            var reader=new ClassReader(data);var node=new ClassNode();reader.accept(node,0);int hits=0;
            for(var m:node.methods)if(m.name.equals("renderLevel"))for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode call && call.owner.equals(LEVEL)&&call.name.equals("render")){
                m.instructions.insert(x,new MethodInsnNode(INVOKESTATIC,HOOK,"end","()V"));hits++;
            }
            if(hits!=1)throw new IOException("Changed level render call");var w=new ClassWriter(reader,0);node.accept(w);return w.toByteArray();
        });
    }
    private static InsnList post(int stage){var a=new InsnList();a.add(new VarInsnNode(ALOAD,0));a.add(new LdcInsnNode(stage));a.add(new MethodInsnNode(INVOKESTATIC,HOOK,"post","(L"+LEVEL+";I)V"));return a;}
}
