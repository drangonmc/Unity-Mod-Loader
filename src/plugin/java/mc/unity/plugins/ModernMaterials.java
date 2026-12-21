package mc.unity.plugins;

import java.lang.classfile.*;
import java.lang.invoke.*;
import net.minecraft.world.level.block.state.properties.Property;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import java.util.Arrays;
import org.bukkit.Material;

/** Modern Bukkit plugins see the non-legacy Material universe and its matching ordinal space. */
public final class ModernMaterials {
    private static final java.util.Set<String> OLD_CLASSES=java.util.Set.of("org/bukkit/inventory/InventoryView","org/bukkit/block/Biome","org/bukkit/Fluid",
        "org/bukkit/Sound","org/bukkit/attribute/Attribute","org/bukkit/Art","org/bukkit/block/banner/PatternType");
    private static final java.util.Set<String> OBJECT_METHODS=java.util.Set.of("getClass()Ljava/lang/Class;","toString()Ljava/lang/String;",
        "notify()V","notifyAll()V","wait()V","wait(J)V","wait(JI)V","equals(Ljava/lang/Object;)Z","hashCode()I");
    private static final String SPIGOT="org/spigotmc/event/entity/";
    private static boolean moved(String name){
        return name.equals(SPIGOT+"EntityMountEvent") || name.equals(SPIGOT+"EntityDismountEvent");
    }
    private static final class Values {
        static final Material[] ALL = Arrays.stream(Material.values()).filter(m -> !m.isLegacy()).toArray(Material[]::new);
    }
    public static Material[] values(){return Values.ALL.clone();}
    static byte[] transform(byte[] bytes,ClassLoader loader) {return transform(bytes,loader,true);}
    static byte[] transform(byte[] bytes,ClassLoader loader,boolean modern) {
        var cf=ClassFile.of();
        var model=cf.parse(bytes);
        // Spigot deprecated its mount event in favour of the identically shaped Bukkit class.
        // Remap the type in descriptors, handlers and stack maps before plugin listener reflection.
        for(var entry:model.constantPool())if(entry instanceof java.lang.classfile.constantpool.Utf8Entry utf && utf.stringValue().contains(SPIGOT)){
            var reader=new org.objectweb.asm.ClassReader(bytes);var writer=new org.objectweb.asm.ClassWriter(0);
            reader.accept(new org.objectweb.asm.commons.ClassRemapper(writer,new org.objectweb.asm.commons.Remapper(org.objectweb.asm.Opcodes.ASM9){
                public String map(String name){return moved(name)?"org/bukkit/event/entity/"+name.substring(SPIGOT.length()):name;}
            }),0);
            bytes=writer.toByteArray();break;
        }
        for(var entry:model.constantPool())if(entry instanceof java.lang.classfile.constantpool.Utf8Entry utf &&
                utf.equalsString(PROPERTY_SWITCH)) {bytes=propertySwitches(bytes);break;}
        return PluginBytecode.rewrite(bytes, (owner,name,desc) -> OLD_CLASSES.contains(owner) || modern && materialValues(owner,name,desc), (className,method) -> {
            for (var insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (OLD_CLASSES.contains(call.owner)) {
                    if(call.name.equals("<init>")) continue;
                    if(OBJECT_METHODS.contains(call.name+call.desc) && call.getOpcode()!=Opcodes.INVOKESTATIC){
                        call.owner="java/lang/Object";
                        call.itf=false;
                        call.setOpcode(Opcodes.INVOKEVIRTUAL);
                    }else{
                        if(call.getOpcode()==Opcodes.INVOKEVIRTUAL)call.setOpcode(Opcodes.INVOKEINTERFACE);
                        call.itf=true;
                    }
                } else if (modern && call.getOpcode()==Opcodes.INVOKESTATIC && materialValues(call.owner,call.name,call.desc)) {
                    // Enum switch tables allocate using the full enum universe.
                    var length = nextInstruction(call);
                    var array = nextInstruction(length);
                    if (length!=null && length.getOpcode()==Opcodes.ARRAYLENGTH && array instanceof IntInsnNode a
                            && a.getOpcode()==Opcodes.NEWARRAY && a.operand==Opcodes.T_INT) continue;
                    call.owner="mc/unity/plugins/ModernMaterials";
                }
            }
        });
    }
    private static final String PROPS="net/minecraft/world/level/block/state/properties/";
    private static final String PROPERTY_SWITCH="(L"+PROPS+"Property;I)I";

    // Modern adapters may use a non-binding Java type switch solely to select the
    // value kind of a property. Keep concrete patterns (casts and calls) unchanged.
    private static byte[] propertySwitches(byte[] bytes){
        var reader=new org.objectweb.asm.ClassReader(bytes);
        var model=new ClassNode();
        reader.accept(model,0);
        boolean changed=false;
        for(var method:model.methods){
            boolean usesValues=false;
            boolean concrete=false;
            for(var insn:method.instructions){
                if(insn instanceof TypeInsnNode type && type.getOpcode()==Opcodes.CHECKCAST && type.desc.startsWith(PROPS))concrete=true;
                if(insn instanceof MethodInsnNode call && call.owner.startsWith(PROPS)){
                    if(!call.owner.equals(PROPS+"Property"))concrete=true;
                    else if(call.name.equals("getPossibleValues"))usesValues=true;
                }
            }
            if(concrete || !usesValues)continue;
            for(var insn:method.instructions){
                if(!(insn instanceof InvokeDynamicInsnNode sw) || !sw.desc.equals(PROPERTY_SWITCH) ||
                        !sw.bsm.getOwner().equals("java/lang/runtime/SwitchBootstraps") || !sw.bsm.getName().equals("typeSwitch"))continue;
                if(sw.bsmArgs.length!=3 || !new java.util.HashSet<>(java.util.List.of(sw.bsmArgs)).equals(java.util.Set.of(
                        org.objectweb.asm.Type.getObjectType(PROPS+"BooleanProperty"),
                        org.objectweb.asm.Type.getObjectType(PROPS+"EnumProperty"),
                        org.objectweb.asm.Type.getObjectType(PROPS+"IntegerProperty"))))continue;
                sw.bsm=new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC,"mc/unity/plugins/ModernMaterials","propertySwitch",sw.bsm.getDesc(),false);
                changed=true;
            }
        }
        if(!changed)return bytes;
        var writer=new org.objectweb.asm.ClassWriter(reader,0);
        model.accept(writer);
        return writer.toByteArray();
    }
    public static CallSite propertySwitch(MethodHandles.Lookup caller,String name,MethodType type,Object... labels)
            throws ReflectiveOperationException {
        var stock=java.lang.runtime.SwitchBootstraps.typeSwitch(caller,name,type,labels).getTarget();
        var fallback=MethodHandles.lookup().findStatic(ModernMaterials.class,"propertyKind",
            MethodType.methodType(int.class,MethodHandle.class,int.class,int.class,Property.class,int.class));
        int integer=java.util.Arrays.asList(labels).indexOf(net.minecraft.world.level.block.state.properties.IntegerProperty.class);
        return new ConstantCallSite(MethodHandles.insertArguments(fallback,0,stock,labels.length,integer));
    }
    private static int propertyKind(MethodHandle stock,int size,int integer,Property<?> property,int from)throws Throwable {
        int result=(int)stock.invokeExact(property,from);
        return result==size && from<=integer && property!=null && property.getValueClass()==Integer.class ? integer : result;
    }
    private static boolean materialValues(String owner,String name,String desc) {
        return owner.equals("org/bukkit/Material") && name.equals("values") && desc.equals("()[Lorg/bukkit/Material;");
    }
    private static AbstractInsnNode nextInstruction(AbstractInsnNode node) {
        if (node==null) return null;
        do { node=node.getNext(); } while (node!=null && node.getOpcode()<0);
        return node;
    }
}
