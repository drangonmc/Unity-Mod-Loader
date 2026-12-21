package mc.unity.bootstrap;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
final class ForgeModels53 {
    static final String TYPE="net/minecraftforge/fluids/FluidType",FLUID="net/minecraft/world/level/material/Fluid",MAN="net/minecraftforge/client/model/data/ModelDataManager",DATA="net/minecraftforge/client/model/data/ModelData";
    static void add(TransformPlan plan,boolean client){
        for(String name:List.of(FLUID,FLUID+"State"))ForgeAction53.install(plan,name,n->{
            if(name.equals(FLUID))n.interfaces.add("mc/unity/adapter/forge/FluidTypeAccess");
            var m=new MethodNode(ACC_PUBLIC,"getFluidType","()L"+TYPE+";",null,null);n.methods.add(m);m.visitVarInsn(ALOAD,0);
            if(name.equals(FLUID))m.visitMethodInsn(INVOKESTATIC,TYPE,"of","(L"+FLUID+";)L"+TYPE+";");
            else{m.visitMethodInsn(INVOKEVIRTUAL,name,"getType","()L"+FLUID+";");m.visitMethodInsn(INVOKEVIRTUAL,FLUID,"getFluidType","()L"+TYPE+";");}
            m.visitInsn(ARETURN);
        });
        if(!client)return;
        String hook="mc/unity/client/PresentationExtensions";
        ForgeAction53.install(plan,"net/minecraft/client/gui/Hud","client extension rendering",n->{
            int fonts=0, effects=0;
            for (var m:n.methods) for(var x:m.instructions.toArray()) if(x instanceof MethodInsnNode call){
                if (m.name.equals("extractSelectedItemName") && call.name.equals("getFont")){
                    var ins=new InsnList();ins.add(new VarInsnNode(ALOAD,0));
                    ins.add(new FieldInsnNode(GETFIELD,n.name,"lastToolHighlight","Lnet/minecraft/world/item/ItemStack;"));
                    ins.add(new MethodInsnNode(INVOKESTATIC,hook,"selectedItemFont","(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/gui/Font;"));m.instructions.insert(call,ins);fonts++;
                } else if(m.name.equals("extractEffects") && call.name.equals("showIcon")){
                    m.instructions.set(call,new MethodInsnNode(INVOKESTATIC,hook,"showIcon","(Lnet/minecraft/world/effect/MobEffectInstance;)Z"));effects++;
                }
            }
            if(fonts!=2 || effects!=1)throw new java.io.IOException("Changed HUD extension anchors");
        });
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
            n.interfaces.add(MAN+"$NeoSource");
            var m=new MethodNode(ACC_PUBLIC,"getModelData","()L"+DATA+";",null,null);n.methods.add(m);m.visitFieldInsn(GETSTATIC,DATA,"EMPTY","L"+DATA+";");m.visitInsn(ARETURN);
        });
        ForgeAction53.install(plan,"net/minecraft/client/renderer/chunk/RenderSectionRegion",n->{
            String local="net/minecraft/client/multiplayer/ClientLevel";
            if(n.fields.stream().noneMatch(f->f.name.equals("level") && f.desc.equals("L"+local+";")))
                throw new java.io.IOException("Missing section world field");
            var getter=new MethodNode(ACC_PUBLIC,"getModelDataManager","()L"+MAN+";",null,null);
            n.methods.add(getter);
            getter.visitVarInsn(ALOAD,0);
            getter.visitFieldInsn(GETFIELD,n.name,"level","L"+local+";");
            getter.visitMethodInsn(INVOKEVIRTUAL,local,"getModelDataManager","()L"+MAN+";",false);
            getter.visitInsn(ARETURN);
        });
        ForgeAction53.install(plan,"net/minecraft/world/level/chunk/LevelChunk","client model snapshots",n->{
            int hooks=0;
            for(var method:n.methods) {
                boolean added=method.name.equals("setBlockEntity") && method.desc.equals("(Lnet/minecraft/world/level/block/entity/BlockEntity;)V");
                boolean removed=method.name.equals("removeBlockEntity") && method.desc.equals("(Lnet/minecraft/core/BlockPos;)V");
                if (!added && !removed) continue;
                hooks++;
                for(var ins:method.instructions.toArray())if(ins.getOpcode()==RETURN) {
                    var publish=new InsnList();
                    publish.add(new VarInsnNode(ALOAD,0));publish.add(new VarInsnNode(ALOAD,1));
                    if(added)publish.add(new MethodInsnNode(INVOKEVIRTUAL,"net/minecraft/world/level/block/entity/BlockEntity","getBlockPos","()Lnet/minecraft/core/BlockPos;",false));
                    publish.add(new MethodInsnNode(INVOKESTATIC,MAN,"changed","(L"+n.name+";Lnet/minecraft/core/BlockPos;)V",false));
                    method.instructions.insertBefore(ins,publish);
                }
            }
            if(hooks!=2)throw new java.io.IOException("Changed client model snapshot anchors");
        });
        ForgeAction53.install(plan,"net/minecraft/client/renderer/ScreenEffectRenderer",n->{
            var water=n.methods.stream().filter(m->m.name.equals("submitWater")).findFirst().orElseThrow();
            int eye=0;
            for (var m:List.copyOf(n.methods)) for(var x:m.instructions.toArray())
                if(x instanceof MethodInsnNode draw && draw.name.equals("submitWater") && draw.desc.equals(water.desc)){
                    var sink=draw.getPrevious();var pose=sink.getPrevious();
                    if(!(sink instanceof VarInsnNode a) || !(pose instanceof VarInsnNode b) || a.getOpcode()!=ALOAD || b.getOpcode()!=ALOAD)
                        throw new java.io.IOException("Changed camera overlay arguments");
                    var check=pose.getPrevious();
                    while(check!=null && !(check instanceof MethodInsnNode invoke && invoke.name.equals("isEyeInFluid"))) check=check.getPrevious();
                    if(check==null)throw new java.io.IOException("Missing camera fluid check");
                    var args=new InsnList();args.add(new VarInsnNode(ALOAD,b.var));args.add(new VarInsnNode(ALOAD,a.var));m.instructions.insertBefore(check,args);
                    m.instructions.set(check,new MethodInsnNode(INVOKESTATIC,hook,"eyeOverlay","(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/tags/TagKey;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)Z"));eye++;
                }
            if(eye!=1)throw new java.io.IOException("Changed fluid overlay anchor");
            var forward=new MethodNode(ACC_PUBLIC|ACC_STATIC,"submitFluid",water.desc.replace(")V","Lnet/minecraft/resources/Identifier;)V"),null,null);n.methods.add(forward);
            for(int j=0;j<4;j++)forward.visitVarInsn(ALOAD,j);
            forward.visitMethodInsn(INVOKESTATIC,n.name,"renderFluid",forward.desc,false);forward.visitInsn(RETURN);
            var copy=new MethodNode(ACC_PUBLIC|ACC_STATIC,"renderFluid",water.desc.replace(")V","Lnet/minecraft/resources/Identifier;)V"),null,null);water.accept(copy);n.methods.add(copy);
            for(var x:copy.instructions.toArray()){
                if(x instanceof VarInsnNode v && v.var>=3)v.var++;
                    else if(x instanceof IincInsnNode increment && increment.var>=3)increment.var++;
                if(x instanceof FrameNode f){while(f.local.size()<3)f.local.add(TOP);f.local.add(3,"net/minecraft/resources/Identifier");}
                if(x instanceof FieldInsnNode f && f.name.equals("UNDERWATER_LOCATION"))copy.instructions.set(x,new VarInsnNode(ALOAD,3));
            }
            if(copy.localVariables!=null)for(var v:copy.localVariables)if(v.index>=3)v.index++;copy.maxLocals++;
        });
    }
}
