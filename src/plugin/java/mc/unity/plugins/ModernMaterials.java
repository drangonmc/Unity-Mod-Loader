package mc.unity.plugins;

import java.lang.classfile.*;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;
import java.util.Arrays;
import org.bukkit.Material;

/** Modern Bukkit plugins see the non-legacy Material universe and its matching ordinal space. */
public final class ModernMaterials {
    private static final class Values {
        static final Material[] ALL = Arrays.stream(Material.values()).filter(m -> !m.isLegacy()).toArray(Material[]::new);
    }
    public static Material[] values(){return Values.ALL.clone();}
    static byte[] transform(byte[] bytes,ClassLoader loader) {
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(loader)));
        var model=cf.parse(bytes);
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
