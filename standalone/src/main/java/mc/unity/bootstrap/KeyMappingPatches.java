package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

final class KeyMappingPatches {
    private static final String MC="net/minecraft/client/", KM=MC+"KeyMapping", IC="com/mojang/blaze3d/platform/InputConstants";
    private static final ClassDesc M=ClassDesc.ofInternalName(KM), KEY=ClassDesc.ofInternalName(IC+"$Key"), TYPE=ClassDesc.ofInternalName(IC+"$Type"),
        CAT=ClassDesc.ofInternalName(KM+"$Category"), EXT=ClassDesc.of("net.neoforged.neoforge.client.extensions.IKeyMappingExtension"),
        MOD=ClassDesc.of("net.neoforged.neoforge.client.settings.KeyModifier"),CT=ClassDesc.of("net.neoforged.neoforge.client.settings.IKeyConflictContext"),
        CONTEXT=ClassDesc.of("net.neoforged.neoforge.client.settings.KeyConflictContext"), HELP=ClassDesc.of("mc.unity.client.KeyBindings");
    private static MethodTypeDesc mt(String s){return MethodTypeDesc.ofDescriptor(s);}
    private static void getter(ClassBuilder c,String field,ClassDesc type,String method,ClassDesc defaults,String fallback){
        c.withMethodBody(method,MethodTypeDesc.of(type),ClassFile.ACC_PUBLIC,b->{
            var ok=b.newLabel();b.aload(0).getfield(M,field,type).dup().ifnonnull(ok).pop().getstatic(defaults,fallback,defaults).labelBinding(ok).areturn();
        });
    }
    static void add(TransformPlan plan){
        plan.add(KM,TransformPlan.Stage.CONTENT, 17,"NeoForge key bindings","contexts, matching and clicks",(cf,model)->{
            String k=KEY.descriptorString(),m=M.descriptorString(),mod=MOD.descriptorString(),ctx=CT.descriptorString(),cat=CAT.descriptorString();
            var faces=new ArrayList<>(model.interfaces().stream().map(v->v.asSymbol()).toList());faces.add(EXT);
            var bytes=cf.transformClass(model,ClassTransform.endHandler(c->{
                c.withInterfaceSymbols(faces);c.withField("unityModifier",MOD,ClassFile.ACC_PRIVATE);c.withField("unityDefaultModifier",MOD,ClassFile.ACC_PRIVATE);c.withField("unityContext",CT,ClassFile.ACC_PRIVATE);
                var forgeModifier=ClassDesc.of("net.minecraftforge.client.settings.KeyModifier");
                c.withMethodBody("getKeyModifier",MethodTypeDesc.of(forgeModifier),ClassFile.ACC_PUBLIC,b->b.aload(0).invokevirtual(M,"getKeyModifier",MethodTypeDesc.of(MOD))
                    .invokevirtual(ClassDesc.of("java.lang.Enum"),"name",mt("()Ljava/lang/String;")).invokestatic(forgeModifier,"valueFromString",MethodTypeDesc.of(forgeModifier,ClassDesc.of("java.lang.String"))).areturn());
                getter(c,"unityModifier",MOD,"getKeyModifier",MOD,"NONE");getter(c,"unityDefaultModifier",MOD,"getDefaultKeyModifier",MOD,"NONE");getter(c,"unityContext",CT,"getKeyConflictContext",CONTEXT,"UNIVERSAL");
                c.withMethodBody("getKey",mt("()"+k),ClassFile.ACC_PUBLIC,b->b.aload(0).getfield(M,"key",KEY).areturn());
                c.withMethodBody("setKeyConflictContext",mt("("+ctx+")V"),ClassFile.ACC_PUBLIC,b->b.aload(0).aload(1).putfield(M,"unityContext",CT).return_());
                c.withMethodBody("setKeyModifierAndCode",mt("("+mod+k+")V"),ClassFile.ACC_PUBLIC,b->{
                    var none=b.newLabel();var ready=b.newLabel();b.aload(1).ifnull(none).aload(1).aload(2).invokevirtual(MOD,"matches",mt("("+k+")Z")).ifeq(ready)
                        .labelBinding(none).getstatic(MOD,"NONE",MOD).astore(1).labelBinding(ready)
                        .getstatic(M,"MAP",ClassDesc.of("java.util.Map")).aload(0).aload(0).getfield(M,"key",KEY).aload(2)
                        .invokestatic(HELP,"changeIndex",mt("(Ljava/util/Map;"+m+k+k+")V"))
                        .aload(0).aload(1).putfield(M,"unityModifier",MOD).aload(0).aload(2).invokevirtual(M,"setKey",mt("("+k+")V")).return_();
                });
                for(boolean withModifier:List.of(false,true))for(boolean typed:List.of(false,true)){
                    String sig="(Ljava/lang/String;"+ctx+(withModifier?mod:"")+(typed?TYPE.descriptorString()+"I":k)+cat+")V";
                    c.withMethodBody("<init>",mt(sig),ClassFile.ACC_PUBLIC,b->{
                        int input=withModifier?4:3;
                        b.aload(0).aload(1);
                        if(typed)b.aload(input).iload(input+1);else b.aload(input).invokevirtual(KEY,"getType",MethodTypeDesc.of(TYPE)).aload(input).invokevirtual(KEY,"getValue",mt("()I"));
                        b.aload(input+(typed?2:1)).invokespecial(M,"<init>",mt("(Ljava/lang/String;"+TYPE.descriptorString()+"I"+cat+")V"));
                        b.aload(0).aload(2).putfield(M,"unityContext",CT);
                        if(withModifier)b.aload(0).aload(3).aload(0).getfield(M,"defaultKey",KEY).invokevirtual(M,"setKeyModifierAndCode",mt("("+mod+k+")V"))
                            .aload(0).aload(0).invokevirtual(M,"getKeyModifier",mt("()"+mod)).putfield(M,"unityDefaultModifier",MOD);
                        b.return_();
                    });
                }
            }));
            return cf.transformClass(cf.parse(bytes),ClassTransform.transformingMethods(method->Set.of("click","set","matches","matchesMouse","isDown","isDefault","same","getTranslatedKeyMessage").contains(method.methodName().stringValue()),(out,element)->{
                if(!(element instanceof CodeModel code)){out.with(element);return;}
                var method=code.parent().orElseThrow();var name=method.methodName().stringValue();
                if(name.equals("same")){out.withCode(b->b.aload(0).aload(1).invokestatic(HELP,"same",mt("("+m+m+")Z")).ireturn());return;}
                out.transformCode(code,(b,e)->{
                    if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(KM) && i.name().equalsString("forAllKeyMappings")){
                        int action=b.allocateLocal(TypeKind.REFERENCE),key=b.allocateLocal(TypeKind.REFERENCE);
                        b.astore(action).astore(key).getstatic(M,"MAP",ClassDesc.of("java.util.Map")).aload(key).aload(action);
                        if(name.equals("set"))b.iload(1).iconst_1().ixor();else b.iconst_0();
                        b.invokestatic(HELP,"apply",mt("(Ljava/util/Map;"+k+"Ljava/util/function/Consumer;Z)V"));return;
                    }
                    if(e instanceof ReturnInstruction ret && ret.opcode()==Opcode.IRETURN){
                        if(name.equals("isDefault")){
                            var no=b.newLabel();var end=b.newLabel();b.ifeq(no).aload(0).invokevirtual(M,"getKeyModifier",mt("()"+mod)).aload(0)
                              .invokevirtual(M,"getDefaultKeyModifier",mt("()"+mod)).if_acmpne(no).iconst_1().goto_(end).labelBinding(no).iconst_0().labelBinding(end);
                        } else {
                            b.aload(0);var arg=method.methodTypeSymbol().parameterCount()==0?null:method.methodTypeSymbol().parameterType(0);
                            if(arg!=null && !arg.equals(KEY))b.aload(1).invokevirtual(arg,"modifiers",mt("()I"));else b.iconst_m1();
                            b.invokestatic(HELP,"match",mt("(Z"+m+"I)Z"));
                        }
                    }else if(e instanceof ReturnInstruction && name.equals("getTranslatedKeyMessage"))
                        b.aload(0).invokestatic(HELP,"label",mt("(Lnet/minecraft/network/chat/Component;"+m+")Lnet/minecraft/network/chat/Component;"));
                    b.with(e);
                });
            }));
        });
        plan.add(MC+"Options",TransformPlan.Stage.CONTENT, 17,"NeoForge key bindings","options persistence",(cf,model)->{
            int[] hits={0,0};boolean[] parsed={false};
            var out=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("processOptions"),(b,e)->{
                if(e instanceof InvokeInstruction i){
                    if(i.owner().asInternalName().equals(KM) && i.name().equalsString("saveString")){hits[0]++;b.invokestatic(HELP,"save",mt("("+M.descriptorString()+")Ljava/lang/String;"));return;}
                    if(i.owner().asInternalName().equals(IC) && i.name().equalsString("getKey") && i.type().equalsString("(Ljava/lang/String;)"+KEY.descriptorString())){parsed[0]=true;return;}
                    if(parsed[0] && i.owner().asInternalName().equals(KM) && i.name().equalsString("setKey")){parsed[0]=false;hits[1]++;b.invokestatic(HELP,"restore",mt("("+M.descriptorString()+"Ljava/lang/String;)V"));return;}
                }
                if(parsed[0] && e instanceof Instruction)throw new IllegalStateException("Changed options key parser");
                b.with(e);
            }));if(hits[0]!=1 || hits[1]!=1)throw new IOException("Missing key options anchor");return out;
        });
        for(boolean mouse:List.of(false,true)){
            String input=MC+(mouse?"MouseHandler":"KeyboardHandler"), event=MC+"input/"+(mouse?"MouseButtonInfo":"KeyEvent");
            plan.add(input,TransformPlan.Stage.CONTENT, 16,"NeoForge key bindings","physical input flags",(cf,model)->{
                int[] hits={0};
                var data=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString(mouse?"onButton":"keyPress"),(b,e)->{
                    if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(KM) && (i.name().equalsString("set") || i.name().equalsString("click"))){
                        hits[0]++;b.aload(mouse?3:4).invokevirtual(ClassDesc.ofInternalName(event),"modifiers",mt("()I"))
                            .invokestatic(HELP,i.name().stringValue(),i.typeSymbol().insertParameterTypes(i.typeSymbol().parameterCount(),ConstantDescs.CD_int));return;
                    }b.with(e);
                }));if(hits[0]!=(mouse?2:5))throw new IOException("Changed "+input+" key dispatch "+hits[0]);return data;
            });
        }
    }
}
