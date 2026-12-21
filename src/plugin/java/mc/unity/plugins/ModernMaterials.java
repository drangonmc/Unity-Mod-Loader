package mc.unity.plugins;

import java.lang.classfile.*;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import java.util.Arrays;
import org.bukkit.Material;

/** Modern Bukkit plugins see the non-legacy Material universe and its matching ordinal space. */
public final class ModernMaterials {
    private static final java.util.Set<String> OLD_CLASSES=java.util.Set.of("org/bukkit/inventory/InventoryView","org/bukkit/block/Biome","org/bukkit/Fluid");
    private static final class Values {
        static final Material[] ALL = Arrays.stream(Material.values()).filter(m -> !m.isLegacy()).toArray(Material[]::new);
    }
    public static Material[] values(){return Values.ALL.clone();}
    static byte[] transform(byte[] bytes,ClassLoader loader) {
        var cf=ClassFile.of();
        var model=cf.parse(bytes);
        // Spigot deprecated its mount event in favour of the identically shaped Bukkit class.
        // Remap the type in descriptors, handlers and stack maps before plugin listener reflection.
        for(var entry:model.constantPool())if(entry instanceof java.lang.classfile.constantpool.Utf8Entry utf && utf.stringValue().contains("org/spigotmc/event/entity/EntityMountEvent")){
            var reader=new org.objectweb.asm.ClassReader(bytes);var writer=new org.objectweb.asm.ClassWriter(0);
            reader.accept(new org.objectweb.asm.commons.ClassRemapper(writer,new org.objectweb.asm.commons.Remapper(org.objectweb.asm.Opcodes.ASM9){
                public String map(String name){return name.equals("org/spigotmc/event/entity/EntityMountEvent")?"org/bukkit/event/entity/EntityMountEvent":name;}
            }),0);
            bytes=writer.toByteArray();break;
        }
        return PluginBytecode.rewrite(bytes, (owner,name,desc) -> OLD_CLASSES.contains(owner) || materialValues(owner,name,desc), (className,method) -> {
            for (var insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (!call.itf && OLD_CLASSES.contains(call.owner)) {
                    if (call.getOpcode()==Opcodes.INVOKEVIRTUAL) call.setOpcode(Opcodes.INVOKEINTERFACE);
                    call.itf = true;
                } else if (call.getOpcode()==Opcodes.INVOKESTATIC && materialValues(call.owner,call.name,call.desc)) {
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
    private static boolean materialValues(String owner,String name,String desc) {
        return owner.equals("org/bukkit/Material") && name.equals("values") && desc.equals("()[Lorg/bukkit/Material;");
    }
    private static AbstractInsnNode nextInstruction(AbstractInsnNode node) {
        if (node==null) return null;
        do { node=node.getNext(); } while (node!=null && node.getOpcode()<0);
        return node;
    }
}
