package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.invoke.MethodType;
import java.util.*;
import java.util.jar.JarFile;
import mc.unity.adapter.forge.InventoryCaps;
import mc.unity.adapter.neoforge.StorageTiles;
import mc.unity.core.Attachments;

/** Verify the real 26.2 transformed methods against the descriptors consumed by the runtime interfaces. */
public final class TransferLazyAnchors {
    private static void check(Map<String,byte[]> patched,ClassFile cf,String owner,Class<?> contract,
                              String getter,Class<?>... args) throws Exception {
        var model=cf.parse(Objects.requireNonNull(patched.get("net/minecraft/"+owner)));
        var method=contract.getDeclaredMethod(getter,args);
        var descriptor=MethodType.methodType(method.getReturnType(),method.getParameterTypes()).descriptorString();
        var hits=model.methods().stream().filter(m->m.methodName().equalsString(getter)
            && m.methodType().equalsString(descriptor) && m.code().isPresent()
            && (m.flags().flagsMask() & ClassFile.ACC_PUBLIC)!=0).count();
        var fields=model.fields().stream().filter(f->f.fieldName().equalsString(getter)
            && f.fieldType().equalsString(method.getReturnType().descriptorString())
            && (f.flags().flagsMask() & ClassFile.ACC_VOLATILE)!=0).count();
        var allocators=model.methods().stream().filter(m->m.methodName().equalsString(getter+"$initialize")
            && m.methodType().equalsString("()"+method.getReturnType().descriptorString())
            && (m.flags().flagsMask() & ClassFile.ACC_SYNCHRONIZED)!=0).count();
        if(hits!=1 || fields!=1 || allocators!=1)
            throw new AssertionError(owner+" "+getter+descriptor+" methods="+hits+" fields="+fields+" allocators="+allocators);
        System.out.println("PASS "+owner+"."+getter+descriptor);
    }

    public static void main(String[] args) throws Exception {
        var plan=new TransformPlan();
        InventoryPatches.add(plan);
        AttachmentPatches.add(plan);
        StoragePatches.add(plan,false);
        CapabilityAttachmentPatches.add(plan,false);
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
            ClassHierarchyResolver.ofResourceParsing(TransferLazyAnchors.class.getClassLoader())));
        try(var jar=new JarFile(args[0])){
            var patched=plan.build(jar,cf);
            check(patched,cf,"world/level/block/entity/BlockEntity",InventoryCaps.Owner.class,"unity$items");
            check(patched,cf,"world/level/Level",StorageTiles.Pending.class,"unityPendingTiles");
            for(String name:List.of("world/level/Level","world/level/chunk/ChunkAccess",
                                    "world/entity/Entity","world/level/block/entity/BlockEntity"))
                check(patched,cf,name,Attachments.Owner.class,"unity$attachments",boolean.class);
        }
    }
}
