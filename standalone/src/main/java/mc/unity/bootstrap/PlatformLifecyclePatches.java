package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

final class PlatformLifecyclePatches {
    private static final String LEVEL="net/minecraft/world/level/Level", SERVER="net/minecraft/server/level/ServerLevel",
        REPO="net/minecraft/server/packs/repository/PackRepository", TYPE="net/minecraft/server/packs/PackType",
        MC="net/minecraft/client/Minecraft", FIND="mc.unity.adapter.common.PackFinders";
    private static MethodTypeDesc sig(String s){return MethodTypeDesc.ofDescriptor(s);}
    static void add(TransformPlan plan,boolean client){
        Expansion52Patches.add(plan,client);
        MiningPatches.add(plan,client);
        BrewingPatches.add(plan,client);ForgeAction53.add(plan);ForgeModels53.add(plan,client);ItemFluidScreenPatches.add(plan,client);
        var dye=ClassDesc.of("net.minecraft.world.item.DyeColor");
        var tag=ClassDesc.of("net.minecraft.tags.TagKey");
        plan.add("net/minecraft/world/item/DyeColor",TransformPlan.Stage.EXTENSIONS, 26,"Common tags","dye and dyed tags",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
            for(String method:List.of("getTag","getDyedTag"))
                b.withMethodBody(method,MethodTypeDesc.of(tag),ClassFile.ACC_PUBLIC,c->c.aload(0)
                    .invokestatic(ClassDesc.of("mc.unity.adapter.common.DyeTags"),method,MethodTypeDesc.of(tag,dye)).areturn());
        })));
        for(var entry:Map.of("ItemTags","ITEM","BlockTags","BLOCK","FluidTags","FLUID").entrySet()){
            String name="net/minecraft/tags/"+entry.getKey();
            var key=ClassDesc.of("net.minecraft.resources.ResourceKey");var id=ClassDesc.of("net.minecraft.resources.Identifier");
            var method=MethodTypeDesc.of(tag,id);
            plan.add(name,TransformPlan.Stage.EXTENSIONS, 26,"Common tags","namespaced tag constructor",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
                if(m.methods().stream().noneMatch(md->md.methodName().equalsString("create") && md.methodTypeSymbol().equals(method)))
                    b.withMethodBody("create",method,ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC,c->c.getstatic(ClassDesc.of("net.minecraft.core.registries.Registries"),entry.getValue(),key)
                        .aload(0).invokestatic(tag,"create",MethodTypeDesc.of(tag,key,id)).areturn());
            })));
        }
        plan.add(REPO,TransformPlan.Stage.CONTENT, 12,"Unity packs","repository registration interface",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(b->{
            var interfaces=new ArrayList<ClassDesc>();model.interfaces().forEach(i->interfaces.add(i.asSymbol()));
            interfaces.add(ClassDesc.of(FIND+"$Target"));b.withInterfaceSymbols(interfaces);
        })));
        var packs=ClassDesc.of(FIND);var type=ClassDesc.ofInternalName(TYPE);
        plan.add("net/minecraft/server/packs/repository/ServerPacksSource",TransformPlan.Stage.CONTENT, 26,"Unity packs","server repositories",(cf,model)->{
            int[] hits={0};var bytes=cf.transformClass(model,ClassTransform.transformingMethods(method->true,(b,e)->{
                if(!(e instanceof CodeModel code)){b.with(e);return;}
                var md=code.parent().orElseThrow();var trusted=md.methodName().equalsString("createVanillaTrustedRepository");
                if(!trusted && !(md.methodName().equalsString("createPackRepository") && md.methodTypeSymbol().parameterCount()==2)){b.with(e);return;}
                b.transformCode(code,(cb,el)->{
                    if(el instanceof ReturnInstruction){hits[0]++;cb.dup().getstatic(type,"SERVER_DATA",type).loadConstant(trusted?1:0)
                        .invokestatic(packs,"attach",sig("(L"+REPO+";L"+TYPE+";Z)V"));}
                    cb.with(el);
                });
            }));if(hits[0]!=2)throw new IOException("Changed server repository construction: "+hits[0]);return bytes;
        });
        NeighborPatches.add(plan);
        GameplayEventPatches.add(plan);
        MultipartPatches.add(plan,client);
        if(client)FluidTintPatches.add(plan);
        SpawnPatches.add(plan,client);
        if(!client)return;
        plan.add(MC,TransformPlan.Stage.CONTENT, 23,"Unity client","resources and orderly shutdown",(cf,model)->{
            int[] hits={0,0};var bytes=cf.transformClass(model,ClassTransform.transformingMethods(md->true,(builder,el)->{
                if(!(el instanceof CodeModel code)){builder.with(el);return;}
                var name=code.parent().orElseThrow().methodName().stringValue();
                builder.transformCode(code,new CodeTransform(){
                    public void atStart(CodeBuilder b){if(name.equals("close")){hits[1]++;b.aload(0).invokestatic(ClassDesc.of("mc.unity.client.ForgeClientEvents"),"stopping",sig("(L"+MC+";)V"));}}
                    public void accept(CodeBuilder b,CodeElement e){
                        b.with(e);
                        if(name.equals("<init>") && e instanceof InvokeInstruction i && i.owner().asInternalName().equals(REPO) && i.name().equalsString("<init>")){
                            hits[0]++;b.dup().getstatic(type,"CLIENT_RESOURCES",type).iconst_0().invokestatic(packs,"attach",sig("(L"+REPO+";L"+TYPE+";Z)V"));
                        }
                    }
                });
            }));if(!Arrays.equals(hits,new int[]{1,1}))throw new IOException("Changed client lifecycle anchors "+Arrays.toString(hits));return bytes;
        });
    }
}
