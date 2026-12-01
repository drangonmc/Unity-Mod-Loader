package mc.unity.plugins;

import java.lang.classfile.*;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;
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
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(loader)));
        var model=cf.parse(bytes);
        // Spigot deprecated its mount event in favour of the identically shaped Bukkit class.
        // Remap the type in descriptors, handlers and stack maps before plugin listener reflection.
        for(var entry:model.constantPool())if(entry instanceof java.lang.classfile.constantpool.Utf8Entry utf && utf.stringValue().contains("org/spigotmc/event/entity/EntityMountEvent")){
            var reader=new org.objectweb.asm.ClassReader(bytes);var writer=new org.objectweb.asm.ClassWriter(0);
            reader.accept(new org.objectweb.asm.commons.ClassRemapper(writer,new org.objectweb.asm.commons.Remapper(org.objectweb.asm.Opcodes.ASM9){
                public String map(String name){return name.equals("org/spigotmc/event/entity/EntityMountEvent")?"org/bukkit/event/entity/EntityMountEvent":name;}
            }),0);
            bytes=writer.toByteArray();model=cf.parse(bytes);break;
        }
        // Older Bukkit compiled InventoryView as a class. The current API declares it as an interface.
        boolean oldView = false;
        for (var e : model.constantPool())
            if (e instanceof MethodRefEntry ref && OLD_CLASSES.contains(ref.owner().asInternalName())) { oldView = true; break; }
        if (oldView) {
            bytes = cf.transformClass(model, ClassTransform.transformingMethodBodies((code, element) -> {
                if (element instanceof InvokeInstruction call && !call.isInterface() &&
                        OLD_CLASSES.contains(call.owner().asInternalName())) {
                    var opcode = call.opcode() == Opcode.INVOKEVIRTUAL ? Opcode.INVOKEINTERFACE : call.opcode();
                    code.invoke(opcode, call.owner().asSymbol(), call.name().stringValue(), call.typeSymbol(), true);
                } else code.with(element);
            }));
            model = cf.parse(bytes);
        }
        boolean rewrite=false;
        for(var entry:model.constantPool())
            if(entry instanceof MethodRefEntry ref && ref.owner().asInternalName().equals("org/bukkit/Material") &&
                ref.name().equalsString("values")) { rewrite=true; break; }
        if(!rewrite)return bytes;
        var owner=ClassDesc.of("mc.unity.plugins.ModernMaterials");
        return cf.transformClass(model,ClassTransform.transformingMethods(m->true,(method,element)->{
            if(!(element instanceof CodeModel body)){method.with(element);return;}
            // All three compilers allocate an int lookup table from the full enum universe.
            var instructions=body.elementStream().filter(Instruction.class::isInstance).map(Instruction.class::cast).toList();
            var tables=new java.util.BitSet();
            for(int i=0;i+2<instructions.size();i++){
                if(instructions.get(i+1).opcode()==Opcode.ARRAYLENGTH &&
                   instructions.get(i+2) instanceof java.lang.classfile.instruction.NewPrimitiveArrayInstruction array &&
                   array.typeKind()==TypeKind.INT)tables.set(i);
            }
            // ClassFile may traverse a code body with fresh instruction objects; match by instruction ordinal.
            var index=new int[]{0};
            method.transformCode(body,(code,e)->{
                if(e instanceof Instruction){
                    boolean lookup=tables.get(index[0]++);
                    if(!lookup && e instanceof InvokeInstruction i && i.opcode()==Opcode.INVOKESTATIC &&
                            i.owner().asInternalName().equals("org/bukkit/Material") && i.name().equalsString("values") &&
                            i.type().equalsString("()[Lorg/bukkit/Material;")){
                        code.invokestatic(owner,"values",i.typeSymbol());return;
                    }
                }
                code.with(e);
            });
        }));
    }
}
