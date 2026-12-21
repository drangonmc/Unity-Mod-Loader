package mc.unity.bootstrap;
import java.io.IOException;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
final class ForgeAction53 {
    private static final String TOOL="mc/unity/adapter/forge/ToolUse53", ITEM="net/minecraft/world/item/",BLOCK="net/minecraft/world/level/block/",
        STATE="L"+BLOCK+"state/BlockState;", CTX="L"+ITEM+"context/UseOnContext;",ACTION="Lnet/minecraftforge/common/ToolAction;";
    interface Edit {void run(ClassNode n)throws IOException;}
    static void install(TransformPlan plan,String owner,Edit edit){
        install(plan,owner,"gameplay hooks",edit);
    }
    static void install(TransformPlan plan,String owner,String anchor,Edit edit){
        plan.addBytes(owner,TransformPlan.Stage.EXTENSIONS, 37,"Platform gameplay",anchor,(cf,data)->{
            var reader=new ClassReader(data);var n=new ClassNode();reader.accept(n,ClassReader.EXPAND_FRAMES);edit.run(n);
            return TransformPlan.emit(cf,reader,n);
        });
    }
    static void add(TransformPlan plan){
        install(plan,ITEM+"BucketItem",n->{
            String fluid="Lnet/minecraft/world/level/material/Fluid;";
            n.interfaces.add("net/neoforged/neoforge/transfer/fluid/FluidUtil$BucketContents");
            var field=n.fields.stream().filter(f->f.desc.equals(fluid) && (f.access&ACC_STATIC)==0).findFirst().orElseThrow();
            var m=new MethodNode(ACC_PUBLIC,"unityContainedFluid","()"+fluid,null,null);n.methods.add(m);
            m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,field.name,fluid);m.visitInsn(ARETURN);
        });
        install(plan,BLOCK+"ComposterBlock",n->{
            var m=new MethodNode(ACC_STATIC|ACC_PUBLIC,"getValue","(L"+ITEM+"ItemStack;)F",null,null);n.methods.add(m);m.visitVarInsn(ALOAD,0);
            m.visitMethodInsn(INVOKESTATIC,"mc/unity/adapter/neoforge/DataMaps","compost",m.desc);m.visitInsn(FRETURN);
        });
        install(plan,ITEM+"ItemStack",n->{
            n.interfaces.add(TOOL+"$Stack");
            var m=new MethodNode(ACC_PUBLIC,"supportsEnchantment","(Lnet/minecraft/core/Holder;)Z",null,null);n.methods.add(m);
            m.visitVarInsn(ALOAD,0);m.visitMethodInsn(INVOKEVIRTUAL,n.name,"getItem","()L"+ITEM+"Item;");m.visitVarInsn(ALOAD,0);m.visitVarInsn(ALOAD,1);
            m.visitMethodInsn(INVOKEVIRTUAL,ITEM+"Item","supportsEnchantment","(L"+n.name+";Lnet/minecraft/core/Holder;)Z");m.visitInsn(IRETURN);
        });
        install(plan,ITEM+"Item",n->{
            n.interfaces.add("mc/unity/adapter/neoforge/CreatorIds$Attributes");
            var owner=new MethodNode(ACC_PUBLIC,"getCreatorModId","(Lnet/minecraft/core/HolderLookup$Provider;L"+ITEM+"ItemStack;)Ljava/lang/String;",null,null);n.methods.add(owner);
            owner.visitVarInsn(ALOAD,1);owner.visitVarInsn(ALOAD,2);owner.visitMethodInsn(INVOKESTATIC,"net/neoforged/neoforge/common/CommonHooks","getDefaultCreatorModId",owner.desc);owner.visitInsn(ARETURN);
            var m=new MethodNode(ACC_PUBLIC,"supportsEnchantment","(L"+ITEM+"ItemStack;Lnet/minecraft/core/Holder;)Z",null,null);n.methods.add(m);
            m.visitVarInsn(ALOAD,1);m.visitVarInsn(ALOAD,2);m.visitMethodInsn(INVOKESTATIC,"mc/unity/adapter/common/SurfaceQueries","supportsDefault",m.desc);m.visitInsn(IRETURN);
        });
        install(plan,BLOCK+"state/BlockState",n->{
            var m=new MethodNode(ACC_PUBLIC,"getToolModifiedState","("+CTX+ACTION+"Z)"+STATE,null,null);n.methods.add(m);
            m.visitVarInsn(ALOAD,0);m.visitVarInsn(ALOAD,1);m.visitVarInsn(ALOAD,2);m.visitVarInsn(ILOAD,3);
            m.visitMethodInsn(INVOKESTATIC,TOOL,"state","("+STATE+CTX+ACTION+"Z)"+STATE);m.visitInsn(ARETURN);
        });
        for(String tool:List.of("AxeItem","HoeItem","ShovelItem"))install(plan,ITEM+tool,n->{
            boolean axe=tool.equals("AxeItem");int calls=0,queries=0;
            if(!tool.equals("HoeItem")){
                n.interfaces.add(TOOL+"$Tables");var m=new MethodNode(ACC_PUBLIC,"unityToolTable","()Ljava/util/Map;",null,null);n.methods.add(m);
                m.visitFieldInsn(GETSTATIC,n.name,axe?"STRIPPABLES":"FLATTENABLES","Ljava/util/Map;");m.visitInsn(ARETURN);
            }
            for(var m:List.copyOf(n.methods)){
                if(m.name.equals("useOn"))for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode i){
                    if(axe && i.name.equals("evaluateNewBlockState")){
                        m.instructions.insertBefore(i,new VarInsnNode(ALOAD,1));
                        m.instructions.set(i,new MethodInsnNode(INVOKESTATIC,TOOL,"evaluate","(L"+n.name+";"+i.desc.substring(1).replace(")Ljava/util/Optional;",CTX+")Ljava/util/Optional;")));
                        calls++;
                    }
                    if(!axe && i.owner.equals("java/util/Map") && i.name.equals("get")){
                        var a=new InsnList();a.add(new InsnNode(POP2));a.add(new VarInsnNode(ALOAD,1));m.instructions.insertBefore(i,a);
                        boolean hoe=tool.equals("HoeItem");m.instructions.set(i,new MethodInsnNode(INVOKESTATIC,TOOL,hoe?"hoe":"shovel","("+CTX+")"+(hoe?"Lcom/mojang/datafixers/util/Pair;":STATE)));calls++;
                    }
                }
                if(axe && m.name.equals("evaluateNewBlockState")){
                    n.interfaces.add(TOOL+"$AxeQuery");
                    var bridge=new MethodNode(ACC_PUBLIC|ACC_SYNTHETIC,"unityEvaluate",m.desc,null,null);n.methods.add(bridge);
                    for(int v=0;v<=4;v++) bridge.visitVarInsn(ALOAD,v);
                    bridge.visitMethodInsn(INVOKESPECIAL,n.name,m.name,m.desc,false);bridge.visitInsn(ARETURN);
                    for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode i){
                        var a=new InsnList();String action;
                        if(i.name.equals("getStripped")){a.add(new InsnNode(SWAP));a.add(new InsnNode(POP));action="AXE_STRIP";}
                        else if(i.owner.endsWith("/WeatheringCopper")&&i.name.equals("getPrevious"))action="AXE_SCRAPE";
                        else if(i.owner.equals("java/util/Optional")&&i.name.equals("map")){a.add(new InsnNode(POP2));a.add(new VarInsnNode(ALOAD,4));action="AXE_WAX_OFF";}
                        else continue;
                        a.add(new FieldInsnNode(GETSTATIC,"net/minecraftforge/common/ToolActions",action,ACTION));
                        m.instructions.insertBefore(i,a);m.instructions.set(i,new MethodInsnNode(INVOKESTATIC,TOOL,"axe","("+STATE+ACTION+")Ljava/util/Optional;"));queries++;
                    }
                }
            }
            if(calls!=1||axe&&queries!=3)throw new IOException("Changed "+tool+" actions: "+calls+"/"+queries);
        });
        install(plan,BLOCK+"BaseFireBlock",n->{
            int hits=0;for(var m:n.methods)if(m.name.equals("onPlace"))for(var x:m.instructions.toArray())if(x instanceof MethodInsnNode i && i.name.equals("findEmptyPortalShape")){
                var a=new InsnList();a.add(new VarInsnNode(ASTORE,m.maxLocals));a.add(new VarInsnNode(ALOAD,2));a.add(new VarInsnNode(ALOAD,3));a.add(new VarInsnNode(ALOAD,m.maxLocals++));
                a.add(new MethodInsnNode(INVOKESTATIC,"net/minecraftforge/event/ForgeEventFactory","onTrySpawnPortal","(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Ljava/util/Optional;)Ljava/util/Optional;"));
                m.instructions.insert(i,a);hits++;
            }if(hits!=1)throw new IOException("Changed portal discovery");
        });
        plan.add(BLOCK+"FarmlandBlock",TransformPlan.Stage.EXTENSIONS, 37,"Forge trampling","veto before conversion",(cf,model)->{
            int[] hits={0};var bytes=cf.transformClass(model,java.lang.classfile.ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("fallOn"),(b,e)->{
                if(e instanceof java.lang.classfile.instruction.InvokeInstruction i && i.name().equalsString("turnToDirt")){
                    var allow=b.newLabel();var end=b.newLabel();
                    b.aload(4).aload(2).aload(1).aload(3).dload(5)
                        .invokestatic(java.lang.constant.ClassDesc.ofInternalName(TOOL),"allowTrample",java.lang.constant.MethodTypeDesc.ofDescriptor(i.type().stringValue().replace(")V","D)Z")))
                        .ifne(allow).pop2().pop2().goto_(end).labelBinding(allow).with(e).labelBinding(end);hits[0]++;
                }else b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed farmland conversion");return bytes;
        });
    }
}
