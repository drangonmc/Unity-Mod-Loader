package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.constant.ClassDesc;
import java.util.*;

/** The ABI reader and class definition must use the same added parent interfaces. */
public final class PlatformInterfaces {
    private static final Map<String,String> FACES=Map.of(
        "net/minecraft/core/component/DataComponentGetter","mc/unity/adapter/common/ComponentSuppliers",
        "net/minecraft/network/protocol/PacketFlow","net/neoforged/neoforge/common/extensions/IPacketFlowExtension");
    public static ClassModel view(ClassModel model){
        String name=model.thisClass().asInternalName();
        if(!FACES.containsKey(name))return model;
        var cf=ClassFile.of();
        return cf.parse(extend(cf,model,FACES.get(name)));
    }
    private static byte[] extend(ClassFile cf,ClassModel model,String parent){
        var list=new LinkedHashSet<ClassDesc>();
        model.interfaces().forEach(i->list.add(i.asSymbol()));
        list.add(ClassDesc.ofInternalName(parent));
        return cf.transformClass(model,ClassTransform.endHandler(b->b.withInterfaceSymbols(List.copyOf(list))));
    }
    static void add(TransformPlan plan){
        FACES.forEach((type,parent)->plan.add(type,TransformPlan.Stage.PLATFORM_ABI,6,"Platform extensions",parent,
            (cf,m)->extend(cf,m,parent)));
    }
    private PlatformInterfaces(){}
}
