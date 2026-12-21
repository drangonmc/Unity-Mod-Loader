package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

/** Retain vanilla tint entry points while exposing the fluid state to mod-provided tint sources. */
final class FluidTintPatches {
    private static final String ROOT="net/minecraft/client/renderer/block/";
    private static final ClassDesc TINT=ClassDesc.of("net.minecraft.client.color.block.BlockTintSource"),
        FLUID=ClassDesc.of("net.neoforged.neoforge.client.fluid.FluidTintSource"),SOURCES=ClassDesc.of("net.neoforged.neoforge.client.fluid.FluidTintSources"),
        FLUID_STATE=ClassDesc.of("net.minecraft.world.level.material.FluidState"),MODEL=ClassDesc.ofInternalName(ROOT+"FluidModel"),
        HOOK=ClassDesc.of("net.neoforged.neoforge.client.ClientHooks");
    static void add(TransformPlan plan){
        for(var target:java.util.List.of(MODEL,MODEL.nested("Unbaked"))){
            String name=target.descriptorString().substring(1,target.descriptorString().length()-1);
            plan.add(name,TransformPlan.Stage.EXTENSIONS, 29,"NeoForge fluid tint","model tint and overload",(cf,m)->{
                var ctor=m.methods().stream().filter(md->md.methodName().equalsString("<init>") && md.methodTypeSymbol().parameterList().getLast().equals(TINT)).findFirst().orElseThrow().methodTypeSymbol();
                int[] count={0};
                var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("<init>")&&md.methodTypeSymbol().equals(ctor),(b,e)->{
                    if(e instanceof FieldInstruction field && field.opcode()==Opcode.PUTFIELD && field.name().equalsString("tintSource")){
                        count[0]++;b.invokestatic(SOURCES,"of",MethodTypeDesc.of(FLUID,TINT));
                    }b.with(e);
                }).andThen(ClassTransform.endHandler(b->{
                    b.withMethodBody("fluidTintSource",MethodTypeDesc.of(FLUID),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(target,"tintSource",TINT).checkcast(FLUID).areturn());
                    b.withMethodBody("<init>",ctor.changeParameterType(ctor.parameterCount()-1,FLUID),ClassFile.ACC_PUBLIC,c->{
                        for(int i=0;i<=ctor.parameterCount();i++)c.aload(i);
                        c.invokespecial(target,"<init>",ctor).return_();
                    });
                })));
                if(count[0]!=1)throw new IOException("Changed fluid model field in "+name);return bytes;
            });
        }
        plan.add(ROOT+"FluidStateModelSet",TransformPlan.Stage.EXTENSIONS, 29,"NeoForge fluid tint","water and mod fluid models",(cf,m)->{
            int[] hits={0,0};var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(out,e)->{
                if(!(e instanceof CodeModel code)){out.with(e);return;}
                boolean bake=code.parent().orElseThrow().methodName().equalsString("bake");
                out.transformCode(code,(b,x)->{
                    if(x instanceof InvokeInstruction i && i.owner().asInternalName().equals("net/minecraft/client/color/block/BlockTintSources") && i.name().equalsString("water")){
                        hits[0]++;b.invokestatic(SOURCES,"water",MethodTypeDesc.of(FLUID));return;
                    }
                    if(bake && x instanceof ReturnInstruction){hits[1]++;b.aload(0).invokestatic(HOOK,"gatherFluidModels",MethodTypeDesc.ofDescriptor("(Ljava/util/Map;Lnet/minecraft/client/resources/model/sprite/MaterialBaker;)Ljava/util/Map;"));}
                    b.with(x);
                });
            }));if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed baked fluid registrations");return bytes;
        });
        plan.add(ROOT+"FluidRenderer",TransformPlan.Stage.EXTENSIONS, 29,"NeoForge fluid tint","actual world fluid state",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->md.methodName().equalsString("tesselate"),(out,e)->{
                if(!(e instanceof CodeModel code)){out.with(e);return;}
                int param=code.parent().orElseThrow().methodTypeSymbol().parameterList().indexOf(FLUID_STATE);
                if(param<0)throw new IllegalStateException("Missing fluid state parameter");
                out.transformCode(code,(b,x)->{
                    if(x instanceof InvokeInstruction i && i.owner().asSymbol().equals(TINT) && i.name().equalsString("colorInWorld")){
                        hits[0]++;b.aload(param+1).invokestatic(HOOK,"worldFluidColor",i.typeSymbol().insertParameterTypes(0,TINT).insertParameterTypes(4,FLUID_STATE));return;
                    }
                    b.with(x);
                });
            }));if(hits[0]!=1)throw new IOException("Changed fluid tessellation tint");return bytes;
        });
    }
}
