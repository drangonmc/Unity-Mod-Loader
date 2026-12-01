package mc.unity.adapter.forge;

import java.io.*;
import java.lang.classfile.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.JarFile;
import javax.script.*;
import com.google.gson.*;
import mc.unity.adapter.Entry;
import mc.unity.adapter.common.PlatformChoice;
import org.openjdk.nashorn.api.scripting.*;
import org.objectweb.asm.*;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

/** Run physical-side method transformers while the independent game domain still owns the definitions. */
public final class CoreModScripts {
    private static final String MANIFEST = "META-INF/coremods.json";
    private static final Set<String> ASM = Set.of("org.objectweb.asm.Opcodes","org.objectweb.asm.Label",
        "org.objectweb.asm.tree.InsnList","org.objectweb.asm.tree.VarInsnNode","org.objectweb.asm.tree.MethodInsnNode",
        "org.objectweb.asm.tree.MethodNode","org.objectweb.asm.tree.InsnNode","org.objectweb.asm.tree.FieldInsnNode",
        "org.objectweb.asm.tree.LabelNode","org.objectweb.asm.tree.LocalVariableNode","org.objectweb.asm.tree.JumpInsnNode","org.objectweb.asm.tree.FieldNode");

    private static String read(JarFile file,String path) throws IOException {
        var entry=file.getJarEntry(path);
        if(entry==null || entry.isDirectory())throw new FileNotFoundException(file.getName()+"!/"+path);
        try(var stream=file.getInputStream(entry)){return new String(stream.readAllBytes(),StandardCharsets.UTF_8);}
    }
    public static void prepare(Collection<JarFile> files, boolean client, Map<String,byte[]> patches,ClassLoader domain) throws Exception {
        for(var file:files){
            if(file.getJarEntry(MANIFEST)==null || PlatformChoice.read(file).kind()!=Entry.Kind.FORGE)continue;
            var scripts=JsonParser.parseString(read(file,MANIFEST)).getAsJsonObject();
            for(var declaration:scripts.entrySet()){
                var path=declaration.getValue().getAsString();
                if(path.startsWith("/") || path.contains("\\") || path.contains(":") || !path.endsWith(".js") ||
                    Arrays.stream(path.split("/",-1)).anyMatch(p->p.isEmpty()||p.equals(".")||p.equals("..")))
                    throw new IOException("Invalid embedded coremod script "+path);
                try{
                    var engine=new NashornScriptEngineFactory().getScriptEngine(new String[]{"--no-syntax-extensions"},domain,ASM::contains);
                    engine.put(ScriptEngine.FILENAME,file.getName()+"!/"+path);
                    engine.eval(read(file,path));
                    var declarations=(JSObject)((Invocable)engine).invokeFunction("initializeCoreMod");
                    for(var id:declarations.keySet()){
                        var transform=(JSObject)declarations.getMember(id);var target=(JSObject)transform.getMember("target");
                        if(!"METHOD".equals(target.getMember("type")))throw new IOException("Unsupported coremod target "+id);
                        String name=(String)target.getMember("class"),method=(String)target.getMember("methodName"),desc=(String)target.getMember("methodDesc");
                        String internal=name.replace('.','/');
                        if(!internal.startsWith("net/minecraft/") && !internal.startsWith("com/mojang/"))throw new IOException("Unsupported coremod owner "+name);
                        if(!client && (internal.startsWith("net/minecraft/client/") || internal.startsWith("com/mojang/blaze3d/")))continue;
                        byte[] input=patches.get(internal);
                        if(input==null)try(var in=domain.getResourceAsStream(internal+".class")){
                            if(in==null)throw new IOException("Missing coremod target "+name);
                            input=in.readAllBytes();
                        }
                        var node=new ClassNode();new ClassReader(input).accept(node,0);
                        var body=node.methods.stream().filter(m->m.name.equals(method)&&m.desc.equals(desc)).findFirst().orElse(null);
                        if(body==null)body=override(domain,node,method,desc);
                        var callback=(JSObject)transform.getMember("transformer");
                        Object result=callback.call(transform,body);
                        if(!(result instanceof MethodNode updated) || !method.equals(updated.name) || !desc.equals(updated.desc))
                            throw new IOException("Invalid method transformer result "+id);
                        node.methods.set(node.methods.indexOf(body),updated);
                        var raw=new ClassWriter(0);node.accept(raw);
                        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(domain)),ClassFile.StackMapsOption.GENERATE_STACK_MAPS);
                        byte[] output=cf.transformClass(cf.parse(raw.toByteArray()),ClassTransform.transformingMethodBodies(
                            m->m.methodName().equalsString(method)&&m.methodType().equalsString(desc),(b,e)->b.with(e)));
                        patches.put(internal,output);
                        System.out.println("[Unity] Applied Forge coremod "+id+" -> "+name+"."+method+desc+" from "+new File(file.getName()).getName());
                    }
                }catch(Exception|LinkageError error){throw new IOException("Loading Forge coremod "+file.getName()+"!/"+path,error);}
            }
        }
    }
    private static MethodNode override(ClassLoader domain,ClassNode owner,String name,String desc)throws IOException{
        if(name.startsWith("<"))throw new IOException("Missing constructor in "+owner.name);
        for(String parent=owner.superName;parent!=null;){
            var cls=new ClassNode();
            try(var in=domain.getResourceAsStream(parent+".class")){if(in==null)break;new ClassReader(in).accept(cls,ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG);}
            var inherited=cls.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst().orElse(null);
            if(inherited!=null){
                if((inherited.access&(Opcodes.ACC_PUBLIC|Opcodes.ACC_PROTECTED))==0 || (inherited.access&(Opcodes.ACC_FINAL|Opcodes.ACC_STATIC|Opcodes.ACC_ABSTRACT))!=0)break;
                var m=new MethodNode(inherited.access&(Opcodes.ACC_PUBLIC|Opcodes.ACC_PROTECTED|Opcodes.ACC_VARARGS),name,desc,null,inherited.exceptions.toArray(String[]::new));
                m.visitVarInsn(Opcodes.ALOAD,0);int slot=1;
                for(var arg:Type.getArgumentTypes(desc)){m.visitVarInsn(arg.getOpcode(Opcodes.ILOAD),slot);slot+=arg.getSize();}
                m.visitMethodInsn(Opcodes.INVOKESPECIAL,owner.superName,name,desc,false);var ret=Type.getReturnType(desc);m.visitInsn(ret.getOpcode(Opcodes.IRETURN));
                m.visitMaxs(Math.max(slot,ret.getSize()),slot);owner.methods.add(m);return m;
            }
            parent=cls.superName;
        }
        throw new IOException("No overridable method "+owner.name+"."+name+desc);
    }
}
