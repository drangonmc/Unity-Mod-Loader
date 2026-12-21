package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class BrewingPatches {
    private static final ClassDesc BREW=ClassDesc.of("net.minecraft.world.item.alchemy.PotionBrewing"), BUILDER=BREW.nested("Builder"),
        HELPER=ClassDesc.of("mc.unity.adapter.neoforge.Brewing"),REG=ClassDesc.of("net.neoforged.neoforge.common.brewing.BrewingRecipeRegistry"),
        RECIPE=ClassDesc.of("net.neoforged.neoforge.common.brewing.IBrewingRecipe"), SIMPLE=ClassDesc.of("net.neoforged.neoforge.common.brewing.BrewingRecipe"),
        LIST=ClassDesc.of("java.util.List"),STACK=ClassDesc.of("net.minecraft.world.item.ItemStack"),ING=ClassDesc.of("net.minecraft.world.item.crafting.Ingredient"),
        ACCESS=ClassDesc.of("net.minecraft.core.RegistryAccess"),FLAGS=ClassDesc.of("net.minecraft.world.flag.FeatureFlagSet");
    private static MethodTypeDesc mt(ClassDesc result,ClassDesc... args){return MethodTypeDesc.of(result,args);}
    static void add(TransformPlan plan,boolean client){
        ContainerDataPatches.add(plan);
        plan.add("net/minecraft/world/item/alchemy/PotionBrewing$Mix",183,"NeoForge brewing","public brewing mix",(cf,m)->cf.transformClass(m,(b,x)->{
            if(x instanceof AccessFlags a)b.withFlags((a.flagsMask()&~(ClassFile.ACC_PRIVATE|ClassFile.ACC_PROTECTED))|ClassFile.ACC_PUBLIC);
            else b.with(x);
        }));
        plan.add("net/minecraft/world/item/alchemy/PotionBrewing",183,"NeoForge brewing","recipe source lists",(cf,m)->cf.transformClass(m,(b,x)->{
            if(x instanceof FieldModel f && Set.of("potionMixes","containerMixes","containers").contains(f.fieldName().stringValue()))
                b.transformField(f,(field,element)->{if(element instanceof AccessFlags flags)field.withFlags((flags.flagsMask()&~ClassFile.ACC_PRIVATE)|ClassFile.ACC_PUBLIC);else field.with(element);});
            else b.with(x);
        }));
        plan.add("net/minecraft/world/item/alchemy/PotionBrewing$Builder",184,"NeoForge brewing","custom recipe builder",(cf,m)->cf.transformClass(m,
            ClassTransform.transformingMethods(md->md.methodName().equalsString("build")||md.methodName().equalsString("<init>"),(out,el)->{
                if(!(el instanceof CodeModel body)){out.with(el);return;}
                boolean build=body.parent().orElseThrow().methodName().equalsString("build");
                out.transformCode(body,(b,x)->{
                    if(x instanceof ReturnInstruction){
                        if(build)b.dup().aload(0).getfield(BUILDER,"unityRecipes",LIST).invokestatic(HELPER,"registry",mt(REG,LIST)).putfield(BREW,"unityRecipes",REG);
                        else b.aload(0).new_(ClassDesc.of("java.util.ArrayList")).dup().invokespecial(ClassDesc.of("java.util.ArrayList"),"<init>",mt(CD_void)).putfield(BUILDER,"unityRecipes",LIST);
                    }b.with(x);
                });
            }).andThen(ClassTransform.endHandler(b->{
                b.withField("unityRecipes",LIST,ClassFile.ACC_PRIVATE|ClassFile.ACC_FINAL);
                b.withMethodBody("addRecipe",mt(CD_void,RECIPE),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(BUILDER,"unityRecipes",LIST).aload(1).invokeinterface(LIST,"add",mt(CD_boolean,CD_Object)).pop().return_());
                b.withMethodBody("addRecipe",mt(CD_void,ING,ING,STACK),ClassFile.ACC_PUBLIC,c->c.aload(0).new_(SIMPLE).dup().aload(1).aload(2).aload(3).invokespecial(SIMPLE,"<init>",mt(CD_void,ING,ING,STACK)).invokevirtual(BUILDER,"addRecipe",mt(CD_void,RECIPE)).return_());
            }))));
        plan.add("net/minecraft/world/item/alchemy/PotionBrewing",184,"NeoForge brewing","registry and event",(cf,m)->{
            int[] hit={0};
            var result=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(out,e)->{
                if(!(e instanceof CodeModel code)){out.with(e);return;}
                String name=code.parent().orElseThrow().methodName().stringValue();
                out.transformCode(code,new CodeTransform(){
                    public void atStart(CodeBuilder b){
                        if(name.equals("hasMix")||name.equals("isIngredient")){
                            var vanilla=b.newLabel();b.aload(0).getfield(BREW,"unityRecipes",REG).aload(1);
                            if(name.equals("hasMix"))b.aload(2).invokevirtual(REG,"hasOutput",mt(CD_boolean,STACK,STACK));
                            else b.invokevirtual(REG,"isValidIngredient",mt(CD_boolean,STACK));
                            b.ifeq(vanilla).iconst_1().ireturn().labelBinding(vanilla);
                        }else if(name.equals("mix")){
                            var vanilla=b.newLabel();b.aload(0).getfield(BREW,"unityRecipes",REG).aload(2).aload(1).invokevirtual(REG,"getOutput",mt(STACK,STACK,STACK))
                                .dup().invokevirtual(STACK,"isEmpty",mt(CD_boolean)).ifne(vanilla).areturn().labelBinding(vanilla).pop();
                        }
                    }
                    public void accept(CodeBuilder b,CodeElement x){
                        if(name.equals("<init>")&&x instanceof ReturnInstruction)b.aload(0).getstatic(HELPER,"EMPTY",REG).putfield(BREW,"unityRecipes",REG);
                        if(name.equals("bootstrap")&&x instanceof InvokeInstruction i&&i.name().equalsString("build")&&i.owner().asSymbol().equals(BUILDER)){
                            hit[0]++;b.dup().invokestatic(HELPER,"register",mt(CD_void,BUILDER));
                        }
                        b.with(x);
                    }
                });
            }).andThen(ClassTransform.endHandler(b->{
                b.withField("unityRecipes",REG,ClassFile.ACC_PRIVATE);
                b.withMethodBody("getRecipes",mt(LIST),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(BREW,"unityRecipes",REG).invokevirtual(REG,"recipes",mt(LIST)).areturn());
                b.withMethodBody("isInput",mt(CD_boolean,STACK),ClassFile.ACC_PUBLIC,c->{
                    var next=c.newLabel();c.aload(0).getfield(BREW,"unityRecipes",REG).aload(1).invokevirtual(REG,"isValidInput",mt(CD_boolean,STACK)).ifeq(next)
                    .iconst_1().ireturn().labelBinding(next).aload(0).aload(1).invokevirtual(BREW,"isContainer",mt(CD_boolean,STACK)).ireturn();});
                b.withMethodBody("bootstrap",mt(BREW,FLAGS,ACCESS),ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC,c->c.aload(0).aload(1).invokestatic(HELPER,"bootstrap",mt(BREW,FLAGS,ACCESS)).areturn());
            })));
            if(hit[0]!=1)throw new IOException("Changed brewing bootstrap");return result;
        });
        for(String owner:client?List.of("net/minecraft/server/MinecraftServer","net/minecraft/client/multiplayer/ClientPacketListener"):List.of("net/minecraft/server/MinecraftServer")){
            plan.add(owner,184,"NeoForge brewing","world registry context",(cf,m)->{
                int[] count={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies((b,x)->{
                    if(x instanceof InvokeInstruction i&&i.owner().asSymbol().equals(BREW)&&i.name().equalsString("bootstrap")){
                        count[0]++;b.aload(0).invokevirtual(ClassDesc.ofInternalName(owner),"registryAccess",mt(ACCESS.nested("Frozen"))).invokestatic(BREW,"bootstrap",mt(BREW,FLAGS,ACCESS));
                    }else b.with(x);
                }));if(count[0]!=1)throw new IOException("Changed brewing caller "+owner+" "+count[0]);return bytes;
            });
        }
    }
}
