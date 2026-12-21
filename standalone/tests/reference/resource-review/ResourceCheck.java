package mc.unity.plugins;

import java.lang.ref.WeakReference;
import java.nio.file.*;
import java.util.*;

public final class ResourceCheck {
    public static void main(String[] args) throws Exception {
        var jar=Path.of(args[0]);
        for(boolean side:new boolean[]{true,false}){
            var loader=new PluginFile.Loader(PluginFile.read(jar),new Host());
            Class<?> type;
            Thread worker;
            try(loader) {
                try(var archive=new java.util.jar.JarFile(jar.toFile())){
                    byte[] original=archive.getInputStream(archive.getJarEntry("qa/resources/ResourceCases.class")).readAllBytes();
                    byte[] rewritten=PluginResources.transform(ModernMaterials.transform(original,loader),loader);
                    if(!Arrays.equals(untouched(original),untouched(rewritten)))throw new AssertionError("unrelated method changed");
                }
                type=loader.loadClass("qa.resources.ResourceCases");
                if(type.getClassLoader()!=loader)throw new AssertionError("parent fixture");
                type.getMethod("combined",boolean.class,boolean.class).invoke(null,false,side);
                type.getMethod("untouched",boolean.class,boolean.class).invoke(null,false,side);
                type.getMethod("prepare",boolean.class).invoke(null,side);
                var collected=new WeakReference<>(new Object());
                for(int i=0;i<30 && collected.get()!=null;i++){ System.gc(); Thread.sleep(25); }
                if(collected.get()!=null || !(boolean)type.getMethod("poolRetained").invoke(null))throw new AssertionError("GC control or pool tracking failed");
                if(!(boolean)type.getMethod("terminatedPruned").invoke(null))throw new AssertionError("terminated executor retained");
                worker=(Thread)type.getField("worker").get(null);
                if(!worker.isAlive() || (int)type.getMethod("ticks").invoke(null)<1)throw new AssertionError("resources never started");
            }
            worker.join(3000);
            for(int i=0;i<100 && namedTimerAlive();i++)Thread.sleep(20);
            if(worker.isAlive() || namedTimerAlive())throw new AssertionError("orphaned thread");
            int count=(int)type.getMethod("ticks").invoke(null);Thread.sleep(80);
            if(count!=(int)type.getMethod("ticks").invoke(null))throw new AssertionError("timer still running");
            System.out.println("PASS same-method absent soft dependency, wide constructor, subclasses, forced GC, periodic timer and interrupted pool: "+side);
        }
    }
    private static byte[] untouched(byte[] cls){
        var method=java.lang.classfile.ClassFile.of().parse(cls).methods().stream().filter(m->m.methodName().equalsString("untouched")).findFirst().orElseThrow();
        return ((java.lang.classfile.attribute.CodeAttribute)method.code().orElseThrow()).codeArray();
    }
    private static boolean namedTimerAlive(){
        return Thread.getAllStackTraces().keySet().stream().anyMatch(t->t.isAlive() && (t.getName().equals("resource-witness-timer") || t.getName().startsWith("derived-")));
    }
}
