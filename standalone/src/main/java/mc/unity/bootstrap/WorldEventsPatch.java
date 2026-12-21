package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

final class WorldEventsPatch {
    private static final ClassDesc EVENTS=ClassDesc.of("mc.unity.adapter.common.WorldEvents");
    static void add(TransformPlan plan){
        for(String family:List.of("PersistentEntitySectionManager","TransientEntitySectionManager")){
            String name="net/minecraft/world/level/entity/"+family+"$Callback";
            plan.add(name,TransformPlan.Stage.GAMEPLAY,18,"Entity transitions","section key change",(cf,m)->{
                int[] hits={0};
                var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("onMove"),(c,e)->{
                    if(e instanceof FieldInstruction field && field.opcode()==Opcode.PUTFIELD && field.name().equalsString("currentSectionKey")){
                        hits[0]++;
                        int old=c.allocateLocal(TypeKind.LONG),next=c.allocateLocal(TypeKind.LONG);
                        c.lstore(next).dup().getfield(type(name),"currentSectionKey",CD_long).lstore(old).lload(next).with(e)
                            .aload(0).getfield(type(name),"entity",type("net/minecraft/world/level/entity/EntityAccess"))
                            .lload(old).lload(next).invokestatic(EVENTS,"section",mt("(Ljava/lang/Object;JJ)V"));
                    }else c.with(e);
                }));
                if(hits[0]!=1)throw new IOException("Section update count "+hits[0]);
                return bytes;
            });
        }
        plan.add(ENTITY,TransformPlan.Stage.GAMEPLAY,18,"Entity transitions","construction",(cf,m)->{
            int[] matches={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("<init>"),(c,e)->{
                if(e instanceof ReturnInstruction){
                    matches[0]++;c.aload(0).invokestatic(EVENTS,"constructed",mt("("+ref(ENTITY)+")V"));
                }
                c.with(e);
            }));
            if(matches[0]!=1)throw new IOException("Unexpected Entity constructors");
            return bytes;
        });
        call(plan,LIVING,"collectEquipmentChanges",LIVING,"equipmentHasChanged",1,(c,i)->
            c.with(i).aload(0).aload(4).aload(5).aload(6).invokestatic(EVENTS,"equipment",
                mt("(Z"+ref(LIVING)+"Lnet/minecraft/world/entity/EquipmentSlot;"+ref(ITEM)+ref(ITEM)+")Z")));
        call(plan,LIVING,"causeFallDamage",ENTITY,"causeFallDamage",1,(c,i)->{
            var decision=EVENTS.nested("Fall");int event=c.allocateLocal(TypeKind.REFERENCE);
            var allow=c.newLabel();
            c.pop().pop().pop2().pop().aload(0).dload(5).fload(3)
                .invokestatic(EVENTS,"fall",MethodTypeDesc.of(decision,type(LIVING),CD_double,CD_float))
                .astore(event).aload(event).ifnonnull(allow).iconst_0().ireturn().labelBinding(allow)
                .aload(event).invokevirtual(decision,"distance",mt("()D")).dstore(5)
                .aload(event).invokevirtual(decision,"multiplier",mt("()F")).fstore(3)
                .aload(0).dload(5).fload(3).aload(4).with(i);
        });
        String ops="net/minecraft/resources/RegistryOps",record=ops+"$HolderLookupAdapter";
        var provider=type("net/minecraft/core/HolderLookup$Provider");
        plan.add(ops,TransformPlan.Stage.EXTENSIONS,13,"Registry ops","lookup provider",(cf,m)->
            cf.transformClass(m,ClassTransform.endHandler(c->{
                var faces=new ArrayList<ClassDesc>();
                m.interfaces().forEach(parent->faces.add(parent.asSymbol()));
                faces.add(EVENTS.nested("Lookups"));
                c.withInterfaceSymbols(faces).withMethodBody("unityRegistries",MethodTypeDesc.of(provider),ClassFile.ACC_PUBLIC,
                    b->b.aload(0).getfield(type(ops),"lookupProvider",type(ops+"$RegistryInfoLookup"))
                        .checkcast(type(record)).getfield(type(record),"lookupProvider",provider).areturn());
            })));
        call(plan,"net/minecraft/server/ReloadableServerRegistries","lambda$scheduleRegistryLoad$0",
            "net/minecraft/server/packs/resources/SimpleJsonResourceReloadListener","scanDirectory",1,
            (c,i)->c.with(i).aload(4).aload(2).invokestatic(EVENTS,"loot",mt("(Ljava/util/Map;"+ref(ops)+")V")));
    }
}
