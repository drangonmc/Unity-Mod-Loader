package mc.unity.bootstrap;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
final class ForgeModels53 {
    static final String TYPE="net/minecraftforge/fluids/FluidType",FLUID="net/minecraft/world/level/material/Fluid",MAN="net/minecraftforge/client/model/data/ModelDataManager",DATA="net/minecraftforge/client/model/data/ModelData";
    static void add(TransformPlan plan,boolean client){
        for(String name:List.of(FLUID,FLUID+"State"))ForgeAction53.install(plan,name,n->{
            var m=new MethodNode(ACC_PUBLIC,"getFluidType","()L"+TYPE+";",null,null);n.methods.add(m);m.visitVarInsn(ALOAD,0);
            if(name.equals(FLUID))m.visitMethodInsn(INVOKESTATIC,TYPE,"of","(L"+FLUID+";)L"+TYPE+";");
            else{m.visitMethodInsn(INVOKEVIRTUAL,name,"getType","()L"+FLUID+";");m.visitMethodInsn(INVOKEVIRTUAL,FLUID,"getFluidType","()L"+TYPE+";");}
            m.visitInsn(ARETURN);
        });
        if(!client)return;
        ForgeAction53.install(plan,"net/minecraft/world/level/BlockGetter",n->{
            n.interfaces.add(MAN+"$World");var m=new MethodNode(ACC_PUBLIC,"getModelDataManager","()L"+MAN+";",null,null);n.methods.add(m);m.visitInsn(ACONST_NULL);m.visitInsn(ARETURN);
        });
        ForgeAction53.install(plan,"net/minecraft/client/multiplayer/ClientLevel",n->{
            n.fields.add(new FieldNode(ACC_PRIVATE|ACC_FINAL,"unityForgeModels","L"+MAN+";",null,null));
            for(var m:n.methods)if(m.name.equals("<init>"))for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode i && i.name.equals("<init>")&&i.owner.equals(n.superName)){
                var a=new InsnList();a.add(new VarInsnNode(ALOAD,0));a.add(new TypeInsnNode(NEW,MAN));a.add(new InsnNode(DUP));a.add(new VarInsnNode(ALOAD,0));
                a.add(new MethodInsnNode(INVOKESPECIAL,MAN,"<init>","(Lnet/minecraft/world/level/Level;)V"));a.add(new FieldInsnNode(PUTFIELD,n.name,"unityForgeModels","L"+MAN+";"));m.instructions.insert(i,a);
            }
            var m=new MethodNode(ACC_PUBLIC,"getModelDataManager","()L"+MAN+";",null,null);n.methods.add(m);
            m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"unityForgeModels","L"+MAN+";");m.visitInsn(ARETURN);
        });
        ForgeAction53.install(plan,"net/minecraft/world/level/block/entity/BlockEntity",n->{
            n.interfaces.add(MAN+"$DataSource");
            var m=new MethodNode(ACC_PUBLIC,"getModelData","()L"+DATA+";",null,null);n.methods.add(m);m.visitFieldInsn(GETSTATIC,DATA,"EMPTY","L"+DATA+";");m.visitInsn(ARETURN);
        });
        ForgeAction53.install(plan,"net/minecraft/client/renderer/ScreenEffectRenderer",n->{
            var water=n.methods.stream().filter(m->m.name.equals("submitWater")).findFirst().orElseThrow();
            var copy=new MethodNode(ACC_PUBLIC|ACC_STATIC,"renderFluid",water.desc.replace(")V","Lnet/minecraft/resources/Identifier;)V"),null,null);water.accept(copy);n.methods.add(copy);
            for(var x:copy.instructions.toArray()){
                if(x instanceof VarInsnNode v && v.var>=3)v.var++;
                if(x instanceof FrameNode f){while(f.local.size()<3)f.local.add(TOP);f.local.add(3,"net/minecraft/resources/Identifier");}
                if(x instanceof FieldInsnNode f && f.name.equals("UNDERWATER_LOCATION"))copy.instructions.set(x,new VarInsnNode(ALOAD,3));
            }
            if(copy.localVariables!=null)for(var v:copy.localVariables)if(v.index>=3)v.index++;copy.maxLocals++;
        });
    }
}
