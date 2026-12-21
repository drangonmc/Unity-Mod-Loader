package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.CD_void;

/** Keep Forge capability providers and invalidation callbacks on the game object that owns them. */
final class CapabilityAttachmentPatches {
    static void add(TransformPlan plan) {
        var state=ClassDesc.of("mc.unity.adapter.forge.AttachedCapabilities");
        var owner=ClassDesc.of("mc.unity.adapter.forge.AttachedCapabilities$Owner");
        for(String key:List.of("world/entity/Entity","world/level/block/entity/BlockEntity","world/item/ItemStack",
                "world/level/Level","world/level/chunk/LevelChunk")){
            String target="net/minecraft/"+key;
            var game=ClassDesc.ofInternalName(target);
            plan.add(target,197,"Forge capabilities","attach and invalidate",(cf,model)->cf.transformClass(model,((ClassTransform)(out,element)->{
                if(element instanceof Interfaces old){
                    var faces=new ArrayList<ClassDesc>();old.interfaces().forEach(face->faces.add(face.asSymbol()));
                    faces.add(owner);out.withInterfaceSymbols(faces);
                } else if(element instanceof MethodModel method){
                    String name=method.methodName().stringValue();
                    String event=switch(name){
                        case "<init>" -> "gather";
                        case "setRemoved" -> "invalidate";
                        case "unsetRemoved","clearRemoved" -> "revive";
                        default -> null;
                    };
                    if (event==null){out.with(element);return;}
                    out.transformMethod(method,MethodTransform.transformingCode((code,ins)->{
                        if(ins instanceof ReturnInstruction)code.aload(0).invokestatic(state,event,MethodTypeDesc.of(CD_void,owner));
                        code.with(ins);
                    }));
                } else out.with(element);
            }).andThen(ClassTransform.endHandler(out->{
                if(model.interfaces().isEmpty())out.withInterfaceSymbols(owner);
                out.withField("unity$forgeCaps",state,ClassFile.ACC_PRIVATE|ClassFile.ACC_VOLATILE);
                out.withMethodBody("unity$getCaps",MethodTypeDesc.of(state),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(game,"unity$forgeCaps",state).areturn());
                out.withMethodBody("unity$setCaps",MethodTypeDesc.of(CD_void,state),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).putfield(game,"unity$forgeCaps",state).return_());
            }))));
        }
    }
}
