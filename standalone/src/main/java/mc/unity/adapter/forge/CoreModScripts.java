package mc.unity.adapter.forge;

import java.io.*;
import java.lang.classfile.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.JarFile;
import java.nio.file.Path;
import java.util.concurrent.*;
import mc.unity.adapter.common.PlatformAbi;
import mc.unity.bootstrap.TransformPlan;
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

    private static final int SCRIPT_LIMIT=1<<20, CLASS_LIMIT=16<<20, MAX_TARGETS=1024;
    private static byte[] read(JarFile file,String path)throws IOException {
        var entry=file.getJarEntry(path);
        if(entry==null || entry.isDirectory())throw new FileNotFoundException(file.getName()+"!/"+path);
        try(var stream=file.getInputStream(entry)){
            var data=stream.readNBytes(SCRIPT_LIMIT+1);
            if(data.length>SCRIPT_LIMIT)throw new IOException("Coremod script exceeds 1 MiB: "+path);
            return data;
        }
    }
    public static void prepare(Collection<JarFile> files,boolean client,Map<String,byte[]> patches,ClassLoader domain)throws Exception {
        for(var file:files){
            if(file.getJarEntry(MANIFEST)==null || PlatformChoice.read(file).kind()!=Entry.Kind.FORGE)continue;
            var scripts=JsonParser.parseString(new String(read(file,MANIFEST),StandardCharsets.UTF_8)).getAsJsonObject();
            if(scripts.size()>128)throw new IOException("Too many coremod scripts in "+file.getName());
            for(var declaration:scripts.entrySet()){
                var path=declaration.getValue().getAsString();
                if(path.startsWith("/") || path.contains("\\") || path.contains(":") || !path.endsWith(".js") ||
                   Arrays.stream(path.split("/",-1)).anyMatch(p->p.isEmpty() || p.equals(".") || p.equals("..")))
                    throw new IOException("Invalid embedded coremod script "+path);
                try{
                    execute(path,read(file,path),client,patches,domain);
                }catch(Exception | LinkageError error){
                    throw new IOException("Loading Forge coremod "+file.getName()+"!/"+path,error);
                }
            }
        }
    }

    private static byte[] receive(DataInputStream input,int limit)throws IOException {
        int length=input.readInt();
        if(length<0 || length>limit)throw new IOException("Invalid coremod message length "+length);
        byte[] bytes=input.readNBytes(length);
        if(bytes.length!=length)throw new EOFException("Truncated coremod message");
        return bytes;
    }
    private static void send(DataOutputStream output,byte[] bytes)throws IOException {
        output.writeInt(bytes.length);
        output.write(bytes);
        output.flush();
    }

    // Interrupting a thread does not stop a JS loop. Keep each script in a finite-lived JVM
    // while the game domain alone resolves targets, checks the result and installs patches.
    private static void execute(String path,byte[] script,boolean client,Map<String,byte[]> patches,ClassLoader domain)throws Exception {
        var java=Path.of(System.getProperty("java.home"),"bin","java");
        var source=Path.of(CoreModScripts.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var worker=new ProcessBuilder(java.toString(),"-Xmx128m","-XX:-UsePerfData",
            "-Djava.io.tmpdir="+System.getProperty("java.io.tmpdir"),"-cp",source.toString(),Worker.class.getName())
            .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        var updates=new LinkedHashMap<String,byte[]>();
        long timeout=Math.clamp(Long.getLong("mc.unity.coremodTimeoutSeconds",30L),1,300);
        var watchdog=Thread.ofVirtual().name("Unity coremod deadline").start(()->{
            try{TimeUnit.SECONDS.sleep(timeout);worker.destroyForcibly();}
            catch(InterruptedException done){Thread.currentThread().interrupt();}
        });
        long start=System.nanoTime();
        try(var input=new DataInputStream(worker.getInputStream());var output=new DataOutputStream(worker.getOutputStream())){
            output.writeUTF(path);send(output,script);
            int count=input.readInt();
            if(count<0 || count>MAX_TARGETS)throw new IOException("Invalid coremod target count "+count);
            for(int i=0;i<count;i++){
                String id=input.readUTF(),internal=input.readUTF().replace('.','/'),method=input.readUTF(),desc=input.readUTF();
                if(!internal.matches("(?:net/minecraft|com/mojang)(?:/[A-Za-z_$][A-Za-z0-9_$]*)+"))
                    throw new IOException("Unsupported coremod owner "+internal);
                if(!client && (internal.startsWith("net/minecraft/client/") || internal.startsWith("com/mojang/blaze3d/"))){
                    send(output,new byte[0]);continue;
                }
                var original=updates.getOrDefault(internal,patches.get(internal));
                if(original==null)try(var stream=domain.getResourceAsStream(internal+".class")){
                    if(stream==null)throw new IOException("Missing coremod target "+internal);
                    original=stream.readAllBytes();
                }
                var node=new ClassNode();new ClassReader(original).accept(node,0);
                if(!node.name.equals(internal))throw new IOException("Wrong coremod target "+internal);
                var body=node.methods.stream().filter(m->m.name.equals(method)&&m.desc.equals(desc)).findFirst().orElse(null);
                if(body==null)body=override(domain,node,method,desc,patches,updates);
                var initial=new ClassWriter(0);node.accept(initial);send(output,initial.toByteArray());
                var returned=new ClassNode();new ClassReader(receive(input,CLASS_LIMIT)).accept(returned,0);
                var updated=returned.methods.stream().filter(m->m.name.equals(method)&&m.desc.equals(desc)).findFirst().orElseThrow();
                if(body.access!=updated.access)throw new IOException("Changed access flags in method transformer "+id);
                node.methods.set(node.methods.indexOf(body),updated);
                var raw=new ClassWriter(0);node.accept(raw);
                var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(domain).cached()),
                    ClassFile.StackMapsOption.GENERATE_STACK_MAPS);
                byte[] result=cf.transformClass(cf.parse(raw.toByteArray()),ClassTransform.transformingMethodBodies(
                    m->m.methodName().equalsString(method)&&m.methodType().equalsString(desc),(b,e)->b.with(e)));
                TransformPlan.verify(cf,internal,result);
                var abi=new PlatformAbi(domain::getResourceAsStream);
                var previous=new HashSet<String>();
                abi.verify(cf.parse(original),reason->{previous.add(reason);return true;});
                abi.verify(cf.parse(result),previous::contains);
                updates.put(internal,result);
                System.out.println("[Unity] Applied Forge coremod "+id+" -> "+internal.replace('/','.')+"."+method+desc+" from "+path);
            }
            int exit=worker.waitFor();
            if(exit!=0)throw new IOException("Coremod worker exited "+exit);
            patches.putAll(updates);
        } catch(IOException failure){
            if(System.nanoTime()-start>=TimeUnit.SECONDS.toNanos(timeout))
                throw new IOException("Coremod execution timed out after "+timeout+" seconds",failure);
            throw failure;
        } finally {
            watchdog.interrupt();
            if(worker.isAlive())worker.destroyForcibly();
        }
    }

    public static final class Worker {
        public static void main(String[] args)throws Exception{
            var output=new DataOutputStream(System.out);
            System.setOut(System.err);
            var input=new DataInputStream(System.in);
            var path=input.readUTF();
            var engine=new NashornScriptEngineFactory().getScriptEngine(new String[]{"--no-syntax-extensions"},
                Worker.class.getClassLoader(),ASM::contains);
            engine.put(ScriptEngine.FILENAME,path);
            engine.eval(new String(receive(input,SCRIPT_LIMIT),StandardCharsets.UTF_8));
            var declarations=(JSObject)((Invocable)engine).invokeFunction("initializeCoreMod");
            var ids=List.copyOf(declarations.keySet());
            output.writeInt(ids.size());output.flush();
            for(String id:ids){
                var transform=(JSObject)declarations.getMember(id);
                var target=(JSObject)transform.getMember("target");
                if(!"METHOD".equals(target.getMember("type")))throw new IOException("Unsupported coremod target "+id);
                var name=(String)target.getMember("methodName");var desc=(String)target.getMember("methodDesc");
                output.writeUTF(id);output.writeUTF((String)target.getMember("class"));output.writeUTF(name);output.writeUTF(desc);output.flush();
                byte[] bytes;
                try{bytes=receive(input,CLASS_LIMIT);}
                catch(EOFException rejected){return;}
                if(bytes.length==0)continue;
                var node=new ClassNode();new ClassReader(bytes).accept(node,0);
                var body=node.methods.stream().filter(m->m.name.equals(name)&&m.desc.equals(desc)).findFirst().orElseThrow();
                Object result=((JSObject)transform.getMember("transformer")).call(transform,body);
                if(!(result instanceof MethodNode updated) || !name.equals(updated.name) || !desc.equals(updated.desc))
                    throw new IOException("Invalid method transformer result "+id);
                node.methods.set(node.methods.indexOf(body),updated);
                var raw=new ClassWriter(0);node.accept(raw);send(output,raw.toByteArray());
            }
        }
    }
    private static MethodNode override(ClassLoader domain,ClassNode owner,String name,String desc,Map<String,byte[]> patches,Map<String,byte[]> updates)throws IOException{
        if(name.startsWith("<"))throw new IOException("Missing constructor in "+owner.name);
        for(String parent=owner.superName;parent!=null;){
            var cls=new ClassNode();
            var patched=updates.getOrDefault(parent,patches.get(parent));
            try(var in=patched==null?domain.getResourceAsStream(parent+".class"):new ByteArrayInputStream(patched)){if(in==null)break;new ClassReader(in).accept(cls,ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG);}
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
