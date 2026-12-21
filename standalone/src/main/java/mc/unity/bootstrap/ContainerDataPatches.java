package mc.unity.bootstrap;

import java.io.IOException;
import java.util.List;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

final class ContainerDataPatches {
    private static final String BREW="net/minecraft/world/item/alchemy/PotionBrewing";
    private static final String MENU="net/minecraft/world/inventory/BrewingStandMenu";
    private static final String SLOT=MENU+"$PotionSlot";
    private static final String STAND="net/minecraft/world/level/block/entity/BrewingStandBlockEntity";
    private static final String STACK="Lnet/minecraft/world/item/ItemStack;";
    private static final String HELPER="mc/unity/adapter/neoforge/Brewing";
    private static final String REG="L"+BREW+";";
    private static void require(int count,int expected,String name) throws IOException {
        if (count!=expected) throw new IOException("Changed "+name+" anchors: "+count);
    }
    static void add(TransformPlan plan) {
        ForgeAction53.install(plan,BREW,"container data",n->n.interfaces.add(HELPER+"$Inputs"));
        ForgeAction53.install(plan,SLOT,"container data",n->{
            n.interfaces.add(HELPER+"$SlotContext");
            n.fields.add(new FieldNode(ACC_PRIVATE,"unityBrewing",REG,null,null));
            var setter=new MethodNode(ACC_PUBLIC,"unityBrewing","("+REG+")V",null,null);
            setter.visitVarInsn(ALOAD,0);setter.visitVarInsn(ALOAD,1);setter.visitFieldInsn(PUTFIELD,SLOT,"unityBrewing",REG);setter.visitInsn(RETURN);
            n.methods.add(setter);
            int count=0;
            for(var m:n.methods) if(m.name.equals("mayPlace"))
                for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode call && call.name.equals("mayPlaceItem")) {
                    var a=new InsnList();a.add(new VarInsnNode(ALOAD,1));a.add(new VarInsnNode(ALOAD,0));a.add(new FieldInsnNode(GETFIELD,SLOT,"unityBrewing",REG));
                    a.add(new MethodInsnNode(INVOKESTATIC,HELPER,"accepts","(Z"+STACK+REG+")Z"));m.instructions.insert(x,a);count++;
                }
            require(count,1,SLOT);
        });
        ForgeAction53.install(plan,MENU,"container data",n->{
            int created=0,quick=0;
            for(var m:n.methods)for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode call && call.owner.equals(SLOT)){
                if(call.name.equals("<init>")){
                    var a=new InsnList();a.add(new InsnNode(DUP));a.add(new VarInsnNode(ALOAD,2));
                    a.add(new FieldInsnNode(GETFIELD,"net/minecraft/world/entity/player/Inventory","player","Lnet/minecraft/world/entity/player/Player;"));
                    a.add(new MethodInsnNode(INVOKEVIRTUAL,"net/minecraft/world/entity/player/Player","level","()Lnet/minecraft/world/level/Level;"));
                    a.add(new MethodInsnNode(INVOKEVIRTUAL,"net/minecraft/world/level/Level","potionBrewing","()"+REG));
                    a.add(new MethodInsnNode(INVOKEVIRTUAL,SLOT,"unityBrewing","("+REG+")V"));m.instructions.insert(call,a);created++;
                }else if(m.name.equals("quickMoveStack") && call.name.equals("mayPlaceItem")){
                    var a=new InsnList();a.add(new VarInsnNode(ALOAD,0));a.add(new InsnNode(ICONST_0));
                    a.add(new MethodInsnNode(INVOKEVIRTUAL,MENU,"getSlot","(I)Lnet/minecraft/world/inventory/Slot;"));
                    a.add(new InsnNode(SWAP));m.instructions.insertBefore(call,a);
                    m.instructions.set(call,new MethodInsnNode(INVOKEVIRTUAL,"net/minecraft/world/inventory/Slot","mayPlace","("+STACK+")Z"));quick++;
                }
            }
            require(created,3,SLOT+" construction");require(quick,1,"quick transfer");
        });
        ForgeAction53.install(plan,STAND,"container data",n->{
            int count=0;
            for(var m:n.methods)if(m.name.equals("canPlaceItem"))for(var x:m.instructions.toArray())
                if(x instanceof FieldInsnNode f && f.name.equals("POTION") && f.getNext() instanceof MethodInsnNode call && call.name.equals("is")){
                    m.instructions.insertBefore(call,new VarInsnNode(ALOAD,0));
                    m.instructions.set(call,new MethodInsnNode(INVOKESTATIC,HELPER,"bottle","("+STACK+"Ljava/lang/Object;Lnet/minecraft/world/level/block/entity/BlockEntity;)Z"));count++;
                }
            require(count,1,"brewing stand inputs");
        });
        String compost="net/minecraft/world/level/block/ComposterBlock";
        for(String type:List.of(compost,compost+"$InputContainer"))ForgeAction53.install(plan,type,"container data",n->{
            int count=0;
            for(var m:n.methods)for(var x:m.instructions.toArray())if(x instanceof FieldInsnNode f && f.name.equals("COMPOSTABLES") &&
                    f.getNext() instanceof VarInsnNode load && load.getOpcode()==ALOAD && load.getNext() instanceof MethodInsnNode item &&
                    item.name.equals("getItem") && item.getNext() instanceof MethodInsnNode lookup &&
                    (lookup.name.equals("getFloat")||lookup.name.equals("containsKey"))){
                boolean chance=lookup.name.equals("getFloat");m.instructions.remove(f);m.instructions.remove(item);
                m.instructions.set(lookup,new MethodInsnNode(INVOKESTATIC,"mc/unity/adapter/neoforge/DataMaps",chance?"compost":"compostable","("+STACK+")"+(chance?"F":"Z")));count++;
            }
            require(count,type.equals(compost)?3:1,"compost lookup in "+type);
        });
    }
}
