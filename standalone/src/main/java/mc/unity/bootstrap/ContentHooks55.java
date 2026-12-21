package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class ContentHooks55 {
    static void add(TransformPlan plan){
        var registry=ClassDesc.of("net.minecraft.core.Registry");
        var callback=ClassDesc.of("net.neoforged.neoforge.registries.callback.RegistryCallback");
        var key=ClassDesc.of("net.minecraft.resources.ResourceKey");
        var hooks=ClassDesc.of("mc.unity.adapter.neoforge.RegistryCallbacks");
        plan.add("net/minecraft/core/Registry",TransformPlan.Stage.EXTENSIONS, 38,"NeoForge registry callbacks","registration",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
            b.withMethodBody("addCallback",MethodTypeDesc.of(CD_void,callback),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1)
                .invokestatic(hooks,"add",MethodTypeDesc.of(CD_void,registry,callback)).return_());
            b.withMethodBody("addCallback",MethodTypeDesc.of(CD_void,CD_Class,callback),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2)
                .invokestatic(hooks,"add",MethodTypeDesc.of(CD_void,registry,CD_Class,callback)).return_());
        })));
        plan.add("net/minecraft/core/MappedRegistry",TransformPlan.Stage.EXTENSIONS, 38,"NeoForge registry callbacks","add and bake",(cf,m)->{
            int[] hits={0,0};var data=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(method,element)->{
                if(!(element instanceof CodeModel code)){method.with(element);return;}
                var md=code.parent().orElseThrow();var name=md.methodName().stringValue();
                boolean register=name.equals("register") && md.methodType().stringValue().endsWith("Lnet/minecraft/core/Holder$Reference;");
                if(!register && !name.equals("freeze")){method.with(element);return;}
                method.transformCode(code,(b,e)->{
                    if(register && e instanceof ReturnInstruction){hits[0]++;b.aload(0).aload(1).aload(2).invokestatic(hooks,"added",MethodTypeDesc.of(CD_void,registry,key,CD_Object));}
                    b.with(e);
                    if(!register && e instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/minecraft/core/MappedRegistry")
                            && call.name().equalsString("refreshTagsInHolders") && call.typeSymbol().equals(MethodTypeDesc.of(CD_void))){
                        hits[1]++;b.aload(0).invokestatic(hooks,"bake",MethodTypeDesc.of(CD_void,registry));
                    }
                });
            }));if(hits[0]!=1 || hits[1]!=1)throw new IOException("Changed registry lifecycle");return data;
        });
        var provider=ClassDesc.of("net.minecraft.core.HolderLookup$Provider");var map=ClassDesc.of("java.util.Map");
        plan.add("net/minecraft/core/component/DataComponentInitializers",TransformPlan.Stage.EXTENSIONS, 38,"NeoForge item defaults","initializer output",(cf,model)->{
            int[] hits={0};
            var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("runInitializers") &&
                    m.methodTypeSymbol().equals(MethodTypeDesc.of(map,provider)),(b,e)->{
                if(e instanceof ReturnInstruction){hits[0]++;b.aload(1).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.ContentEvents"),"apply",MethodTypeDesc.of(map,map,provider));}
                b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed item initializer output");return result;
        });
        var builder=ClassDesc.of("net.minecraft.world.entity.ai.attributes.AttributeSupplier$Builder");
        var immutable=ClassDesc.of("com.google.common.collect.ImmutableMap");var accumulator=immutable.nested("Builder");
        plan.add(builder.descriptorString().substring(1,builder.descriptorString().length()-1),TransformPlan.Stage.EXTENSIONS, 38,"NeoForge attribute builder","query and merge",(cf,m)->{
            int[] builds={0};
            var methods=ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("build"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(accumulator) && call.typeSymbol().equals(MethodTypeDesc.of(immutable))){
                    builds[0]++;b.invokevirtual(accumulator,"buildKeepingLast",MethodTypeDesc.of(immutable));return;
                }
                b.with(e);
            });
            var result=cf.transformClass(m,methods.andThen(ClassTransform.endHandler(b->b.withMethodBody("hasAttribute",
                MethodTypeDesc.of(CD_boolean,ClassDesc.of("net.minecraft.core.Holder")),ClassFile.ACC_PUBLIC,c->c.aload(0)
                .getfield(builder,"builder",accumulator).invokevirtual(accumulator,"buildKeepingLast",MethodTypeDesc.of(immutable))
                .aload(1).invokevirtual(immutable,"containsKey",MethodTypeDesc.of(CD_boolean,CD_Object)).ireturn()))));
            if(builds[0]!=1)throw new IOException("Changed attribute builder");return result;
        });
    }
}
