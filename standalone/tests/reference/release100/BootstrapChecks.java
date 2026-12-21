package mc.unity.bootstrap;

import java.io.*;
import java.lang.classfile.ClassFile;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.jar.*;
import mc.unity.adapter.common.*;
import mc.unity.adapter.forge.CoreModScripts;
import net.jodah.typetools.TypeResolver;
import org.objectweb.asm.*;
import static org.objectweb.asm.Opcodes.*;

public final class BootstrapChecks {
    private static final ClassLoader DOMAIN=BootstrapChecks.class.getClassLoader();
    private static final class Domain extends ClassLoader {
        Domain(){super(DOMAIN);}
        Class<?> define(byte[] bytes){return defineClass(null,bytes,0,bytes.length);}
    }
    public static final class Sample extends net.neoforged.bus.api.Event {}
    public static final class CallSite {
        public static Consumer<Sample> listener() {return e->{};}
    }
    private static void check(boolean value,String detail){if(!value)throw new AssertionError(detail);}
    private static byte[] conditional(){
        var bytes=new ClassWriter(ClassWriter.COMPUTE_MAXS);
        bytes.visit(V17,ACC_PUBLIC,"qa/OptionalCase",null,"java/lang/Object",null);
        var code=bytes.visitMethod(ACC_PUBLIC|ACC_STATIC,"run","(Z)I",null,null);
        code.visitCode();
        var safe=new Label();
        code.visitVarInsn(ILOAD,0);code.visitJumpInsn(IFEQ,safe);
        code.visitTypeInsn(NEW,"net/minecraftforge/unavailable/MissingEvent");code.visitInsn(DUP);
        code.visitMethodInsn(INVOKESPECIAL,"net/minecraftforge/unavailable/MissingEvent","<init>","()V",false);
        code.visitMethodInsn(INVOKESTATIC,"java/lang/Integer","parseInt","(Ljava/lang/String;)I",false);
        code.visitInsn(IRETURN);code.visitLabel(safe);code.visitFrame(F_SAME,0,null,0,null);
        code.visitInsn(ICONST_5);code.visitInsn(IRETURN);code.visitMaxs(0,0);code.visitEnd();
        bytes.visitEnd();return bytes.toByteArray();
    }
    private static void verifyGuard()throws Exception{
        var input=conditional();
        var guard=OptionalLinkage.transformer();
        try(var pool=Executors.newFixedThreadPool(8)){
            var futures=new ArrayList<Future<byte[]>>();
            for(int i=0;i<32;i++)futures.add(pool.submit(()->guard.apply("optional.jar",input)));
            for(var future:futures){
                var method=new Domain().define(future.get()).getMethod("run",boolean.class);
                check(method.invoke(null,false).equals(5),"cold branch");
                try{method.invoke(null,true);throw new AssertionError("missing guard");}
                catch(InvocationTargetException failure){
                    check(failure.getCause().getClass()==LinkageError.class,"expected explicit guard: "+failure.getCause());
                }
            }
        }finally{OptionalLinkage.clear();}
        System.out.println("PASS guarded verifier / concurrent definitions=32");
    }

    private static void verifyLambda()throws Exception{
        String path=CallSite.class.getName().replace('.','/')+".class";
        try(var in=DOMAIN.getResourceAsStream(path)){
            var type=new Domain().define(TypedListeners.adapt(in.readAllBytes(),DOMAIN));
            var listener=type.getMethod("listener").invoke(null);
            check(TypeResolver.resolveRawArgument(Consumer.class,listener.getClass())==Sample.class,"wrong inferred event");
        }
        System.out.println("PASS typed lambda via instantiated SAM descriptor");
    }

    private static void entry(JarOutputStream out,String path,String content)throws Exception{
        out.putNextEntry(new JarEntry(path));out.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));out.closeEntry();
    }
    private static void coremod(String name,String script,boolean success)throws Exception{
        Path file=Path.of(name+".jar");
        try(var jar=new JarOutputStream(Files.newOutputStream(file))){
            entry(jar,"META-INF/mods.toml","modLoader=\"javafml\"");
            entry(jar,"META-INF/coremods.json","{\"fixture\":\"main.js\"}");
            entry(jar,"main.js",script);
        }
        var result=new HashMap<String,byte[]>();
        try(var jar=new JarFile(file.toFile())){
            try {
                CoreModScripts.prepare(List.of(jar),false,result,DOMAIN);
                check(success && result.size()==1,"invalid script was accepted "+name);
            }catch(IOException error){
                if(success)throw error;
                check(result.isEmpty(),"published invalid script");
                String msg=error.getCause().getMessage();
                check(msg.contains(switch(name){
                    case "timeout" -> "timed out";
                    case "path" -> "Unsupported coremod owner";
                    case "oversize" -> "exceeds";
                    case "unsupported" -> "Unsupported platform type";
                    default -> throw new AssertionError(name);
                }),msg);
            }
        }
        Files.delete(file);
        System.out.println("PASS coremod "+name);
    }
    private static void access()throws Exception {
        String owner="qa/AccessBoundary";
        var writer=new ClassWriter(0);
        writer.visit(V17,ACC_PUBLIC|ACC_INTERFACE|ACC_ABSTRACT,owner,null,"java/lang/Object",null);
        writer.visitField(ACC_PUBLIC|ACC_STATIC|ACC_FINAL,"VALUE","I",null,1).visitEnd();
        writer.visitMethod(ACC_PUBLIC|ACC_ABSTRACT,"read","()I",null,null).visitEnd();
        var init=writer.visitMethod(ACC_STATIC,"<clinit>","()V",null,null);
        init.visitCode();init.visitInsn(RETURN);init.visitMaxs(0,0);init.visitEnd();writer.visitEnd();
        var loader=new ClassLoader(DOMAIN){
            @Override public InputStream getResourceAsStream(String path) {
                return path.equals(owner+".class")?new ByteArrayInputStream(writer.toByteArray()):super.getResourceAsStream(path);
            }
        };
        Path file=Path.of("flags.jar");
        try(var out=new JarOutputStream(Files.newOutputStream(file))){
            entry(out,"META-INF/mods.toml","modLoader=\"javafml\"");
            entry(out,"META-INF/accesstransformer.cfg","public+f qa.AccessBoundary\npublic-f qa.AccessBoundary VALUE\npublic+f qa.AccessBoundary *()\n");
        }
        try(var jar=new JarFile(file.toFile())){
            var overlay=AccessTransforms.prepare(List.of(jar),loader,false);
            var type=new Domain().define(overlay.get(owner));
            check(type.isInterface() && java.lang.reflect.Modifier.isFinal(type.getField("VALUE").getModifiers()) &&
                !java.lang.reflect.Modifier.isFinal(type.getMethod("read").getModifiers()),"invalid interface flags");
        }
        Files.delete(file);
        System.out.println("PASS access transformer JVM flags");
    }
    private static void absentAccessRules()throws Exception{
        String owner="qa/ConditionalTarget";
        var writer=new ClassWriter(0);
        writer.visit(V17,ACC_PUBLIC,owner,null,"java/lang/Object",null);
        writer.visitField(ACC_PRIVATE,"live","I",null,null).visitEnd();
        writer.visitEnd();
        var loader=new ClassLoader(DOMAIN){
            @Override public InputStream getResourceAsStream(String path){
                return path.equals(owner+".class")?new ByteArrayInputStream(writer.toByteArray()):super.getResourceAsStream(path);
            }
        };
        for(String mode:List.of("unused","symbolic","reflective","strict")){
            Path file=Files.createTempFile(Path.of("."),"rules-",".jar");
            try {
                try(var out=new JarOutputStream(Files.newOutputStream(file))){
                    entry(out,"META-INF/neoforge.mods.toml","modLoader=\"javafml\"");
                    entry(out,"META-INF/accesstransformer.cfg","public qa.ConditionalTarget absent\npublic qa.ConditionalTarget live\n");
                    if(mode.equals("symbolic") || mode.equals("reflective")){
                        var caller=new ClassWriter(0);
                        caller.visit(V17,ACC_PUBLIC,"qa/Caller",null,"java/lang/Object",null);
                        if(mode.equals("symbolic"))caller.newField(owner,"absent","I");else caller.newConst("absent");
                        caller.visitEnd();
                        out.putNextEntry(new JarEntry("qa/Caller.class"));out.write(caller.toByteArray());out.closeEntry();
                    }
                }
                if(mode.equals("strict"))System.setProperty("mc.unity.strictAccessTransformers","true");
                try(var jar=new JarFile(file.toFile())){
                    var result=AccessTransforms.prepare(List.of(jar),loader,false);
                    check(mode.equals("unused"),"accepted "+mode);
                    check(new Domain().define(result.get(owner)).getField("live")!=null,"active rule lost");
                }catch(IOException expected){
                    if(mode.equals("unused") || !String.valueOf(expected.getCause()).contains("Missing access member"))throw expected;
                }
            }finally{
                System.clearProperty("mc.unity.strictAccessTransformers");Files.delete(file);
            }
        }
        System.out.println("PASS unused access member skipped, direct/reflective/strict retained");
    }
    public static void main(String[] args)throws Exception{
        verifyGuard();verifyLambda();access();absentAccessRules();
        var plan=new TransformPlan();plan.add("qa/Test",TransformPlan.Stage.PLATFORM_ABI,5,"old","member",(f,m)->null);
        try{plan.add("qa/Test",45,"duplicate","member",(f,m)->null);throw new AssertionError("legacy collision");}
        catch(IllegalArgumentException expected){}
        String script="function initializeCoreMod(){return {sample:{target:{type:'METHOD',class:'net.minecraft.core.BlockPos',methodName:'getX',methodDesc:'(J)I'},transformer:function(m){return m;}}};}";
        coremod("healthy",script,true);
        coremod("path",script.replace("net.minecraft.core.BlockPos","net.minecraft...invalid"),false);
        coremod("oversize"," ".repeat(1_048_577),false);
        coremod("unsupported",script.replace("return m;","var I=Java.type('org.objectweb.asm.tree.MethodInsnNode');m.instructions.insert(new I(184,'net/minecraftforge/absent/NoSuch','run','()V',false));return m;"),false);
        System.setProperty("mc.unity.coremodTimeoutSeconds","2");
        coremod("timeout","while(true){}",false);
    }
}
