package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.attribute.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

/** Access used by the NeoForge configuration screen, shared by javac and the runtime. */
public final class ClientApiAccess {
    private static final String MODELS="net/minecraft/client/renderer/block/BuiltInBlockModels";
    private static final Set<String> EXPOSED=Set.of(MODELS+"$Builder",MODELS+"$ModelFactory");
    static final Map<String,Set<String>> MEMBERS=Map.of(
        MODELS,Set.of(),MODELS+"$ModelFactory",Set.of(),MODELS+"$Builder",Set.of("put(Lnet/minecraft/client/renderer/block/model/BlockModel$Unbaked;Lnet/minecraft/world/level/block/Block;)V","put(L"+MODELS+"$ModelFactory;Lnet/minecraft/world/level/block/Block;)V","put(L"+MODELS+"$ModelFactory;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/world/level/block/Block;)V"),
        "net/minecraft/client/OptionInstance",Set.of("caption:Lnet/minecraft/network/chat/Component;","toString:Ljava/util/function/Function;"),
        "net/minecraft/client/gui/components/AbstractSelectionList",Set.of("clearEntries()V"));
    static byte[] expose(ClassFile cf,ClassModel model)throws IOException{
        var names=MEMBERS.get(model.thisClass().asInternalName());var seen=new HashSet<String>();
        byte[] bytes=cf.transformClass(model,(b,e)->{
            if(e instanceof AccessFlags flags && EXPOSED.contains(model.thisClass().asInternalName()))b.withFlags((flags.flagsMask()&~7)|ClassFile.ACC_PUBLIC);
            else if(e instanceof InnerClassesAttribute inner)b.with(InnerClassesAttribute.of(inner.classes().stream().map(i->
                EXPOSED.contains(i.innerClass().asInternalName())?InnerClassInfo.of(i.innerClass(),i.outerClass(),i.innerName(),(i.flagsMask()&~7)|ClassFile.ACC_PUBLIC):i).toList()));
            else if(e instanceof FieldModel f && names.contains(f.fieldName().stringValue()+":"+f.fieldType().stringValue())){
                seen.add(f.fieldName().stringValue()+":"+f.fieldType().stringValue());
                b.transformField(f,(field,el)->{if(el instanceof AccessFlags flags)field.withFlags((flags.flagsMask()&~7)|ClassFile.ACC_PUBLIC);else field.with(el);});
            }else if(e instanceof MethodModel m && names.contains(m.methodName().stringValue()+m.methodType().stringValue())){
                seen.add(m.methodName().stringValue()+m.methodType().stringValue());
                b.transformMethod(m,(method,el)->{if(el instanceof AccessFlags flags)method.withFlags((flags.flagsMask()&~7)|ClassFile.ACC_PUBLIC);else method.with(el);});
            }else b.with(e);
        });
        if(!seen.equals(names))throw new IOException("Changed configuration screen access: "+seen);
        return bytes;
    }
    public static void main(String[] args)throws Exception{
        var cf=ClassFile.of();
        try(var jar=new JarFile(args[0])){
            for(var owner:MEMBERS.keySet()){
                var target=Path.of(args[1],owner+".class");Files.createDirectories(target.getParent());
                try(var in=jar.getInputStream(jar.getJarEntry(owner+".class"))){Files.write(target,expose(cf,cf.parse(in.readAllBytes())));}
            }
        }
    }
}
