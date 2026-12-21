package mc.unity.adapter.neoforge;

import java.io.*;
import java.lang.classfile.*;
import java.lang.constant.ConstantDescs;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import net.neoforged.neoforgespi.transformation.*;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/** One graph per game loader. It never loads transformation services from an unrelated platform. */
public final class ProcessorServices implements BiFunction<String,byte[],byte[]> {
    private static final ProcessorName MIXIN=ClassProcessorIds.MIXIN, FRAMES=ClassProcessorIds.COMPUTING_FRAMES;
    private final BiFunction<String,byte[],byte[]> mixins;
    private final Function<String,byte[]> original,prepared;
    private final List<ProcessorName> order;
    private final Map<ProcessorName,ClassProcessor> byName;
    private final Set<String> complete=ConcurrentHashMap.newKeySet();
    private final ThreadLocal<Set<String>> reading=ThreadLocal.withInitial(HashSet::new);
    private final ClassFile frames;

    public static BiFunction<String,byte[],byte[]> install(Set<Path> archives,
            BiFunction<String,byte[],byte[]> mixins,Function<String,byte[]> original,Function<String,byte[]> prepared){
        var found=new ArrayList<ClassProcessor>();
        var context=new ClassProcessorProvider.Context();
        discover(ClassProcessor.class,archives,found::add);
        discover(ClassProcessorProvider.class,archives,provider->provider.createProcessors(context,found::add));
        if(found.isEmpty())return null;
        return new ProcessorServices(found,mixins,original,prepared);
    }
    private static <T> void discover(Class<T> service,Set<Path> archives,Consumer<T> install){
        var domain=ProcessorServices.class.getClassLoader();
        for(var provider:ServiceLoader.load(service,domain).stream().toList()){
            var source=provider.type().getProtectionDomain().getCodeSource();
            if(source==null || provider.type().getClassLoader()!=domain)continue;
            try {
                if(!archives.contains(Path.of(source.getLocation().toURI()).toAbsolutePath().normalize()))continue;
            } catch(java.net.URISyntaxException ex){throw new IllegalStateException("Invalid processor origin",ex);}
            install.accept(provider.get());
        }
    }
    private ProcessorServices(List<ClassProcessor> processors,BiFunction<String,byte[],byte[]> mixins,
                              Function<String,byte[]> original,Function<String,byte[]> prepared){
        this.mixins=mixins;this.original=original;this.prepared=prepared;
        var names=new LinkedHashMap<ProcessorName,ClassProcessor>();
        for(var service:processors){
            var id=Objects.requireNonNull(service.name());
            if(id.equals(FRAMES) || id.equals(MIXIN) || id.equals(ClassProcessorIds.ACCESS_TRANSFORMERS) ||
                    names.putIfAbsent(id,service)!=null)throw new IllegalStateException("Duplicate class processor "+id);
            if(!service.generatesPackages().isEmpty())throw new UnsupportedOperationException("Generated module packages are not available for "+id);
            if(service.runsBefore().contains(ClassProcessorIds.ACCESS_TRANSFORMERS))
                throw new UnsupportedOperationException("Access transforms already installed before "+id);
        }
        byName=Map.copyOf(names);
        order=sort(byName);
        var resolver=ClassHierarchyResolver.ofResourceParsing(ProcessorServices.class.getClassLoader())
            .orElse(name->ClassHierarchyResolver.ClassHierarchyInfo.ofClass(ConstantDescs.CD_Object));
        frames=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(resolver),ClassFile.StackMapsOption.GENERATE_STACK_MAPS);
        var chain=new LinkedHashMap<ProcessorName,ClassProcessor>();
        for(var id:order)if(byName.containsKey(id))chain.put(id,byName.get(id));
        var linked=Collections.unmodifiableSequencedMap(chain);
        for(int i=0;i<order.size();i++){
            int stop=i;
            var processor=byName.get(order.get(i));
            if(processor!=null)processor.link(new ClassProcessor.LinkContext(linked,name->view(name,stop)));
        }
        System.out.println("[Unity] Class processor order "+order);
    }
    private static List<ProcessorName> sort(Map<ProcessorName,ClassProcessor> registered){
        var dependencies=new HashMap<ProcessorName,Set<ProcessorName>>();
        for(var id:registered.keySet())dependencies.put(id,new HashSet<>());
        dependencies.put(FRAMES,new HashSet<>());dependencies.put(MIXIN,new HashSet<>(Set.of(FRAMES)));
        for(var entry:registered.entrySet()){
            var id=entry.getKey();var handler=entry.getValue();
            for(var before:handler.runsBefore())if(!before.equals(id) && dependencies.containsKey(before))dependencies.get(before).add(id);
            for(var after:handler.runsAfter())if(!after.equals(id) && dependencies.containsKey(after))dependencies.get(id).add(after);
        }
        Comparator<ProcessorName> hint=Comparator.comparing(id->id.equals(FRAMES)?ClassProcessor.OrderingHint.EARLY:
            id.equals(MIXIN)?ClassProcessor.OrderingHint.LATE:registered.get(id).orderingHint());
        var sorted=new ArrayList<ProcessorName>();
        while(!dependencies.isEmpty()){
            var next=dependencies.entrySet().stream().filter(e->e.getValue().isEmpty()).map(Map.Entry::getKey)
                .min(hint.thenComparing(Comparator.naturalOrder()))
                .orElseThrow(()->new IllegalStateException("Class processor ordering cycle "+dependencies));
            dependencies.remove(next);sorted.add(next);
            dependencies.values().forEach(values->values.remove(next));
        }
        return List.copyOf(sorted);
    }
    private byte[] view(String name,int stop)throws ClassNotFoundException{
        if(name.isEmpty() || name.indexOf('/')>=0 || name.indexOf('\\')>=0 || name.indexOf(':')>=0 ||
                name.startsWith(".") || name.endsWith(".") || name.contains(".."))throw new ClassNotFoundException(name);
        var input=prepared.apply(name);
        if(input==null)throw new ClassNotFoundException(name);
        return run(name,input,stop,false).clone();
    }
    private static byte[] digest(byte[] input){
        try{return MessageDigest.getInstance("SHA-256").digest(input);}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    @Override public byte[] apply(String name,byte[] bytes){return run(name,bytes,order.size(),true);}
    private byte[] run(String name,byte[] bytes,int stop,boolean loading){
        var active=reading.get();String key=stop+":"+name;
        if(!active.add(key))throw new IllegalStateException("Recursive class processor read "+key);
        try{
            var type=Type.getObjectType(name.replace('.','/'));
            var selection=new ClassProcessor.SelectionContext(type,false);
            var selected=new ArrayList<ClassProcessor>();
            for(int i=0;i<stop;i++){
                var id=order.get(i);
                if(id.equals(FRAMES))continue;
                if(id.equals(MIXIN)){
                    if(mixins!=null)bytes=mixins.apply(name,bytes);
                    continue;
                }
                var processor=byName.get(id);
                if(!processor.handlesClass(selection))continue;
                var input=new ClassReader(bytes);var node=new ClassNode();
                input.accept(node,ClassReader.EXPAND_FRAMES);
                var context=new ClassProcessor.TransformationContext(type,node,false,(op,args)->
                    System.getLogger("mc.unity.processors").log(System.Logger.Level.DEBUG,"{0} {1} {2}",id,name,op),
                    ()->digest(Objects.requireNonNull(original.apply(name))));
                var flags=Objects.requireNonNull(processor.processClass(context));
                selected.add(processor);
                if(flags==ClassProcessor.ComputeFlags.NO_REWRITE)continue;
                if(!type.getInternalName().equals(node.name))throw new IllegalArgumentException("Class renamed by "+id);
                boolean compute=flags==ClassProcessor.ComputeFlags.COMPUTE_FRAMES;
                if(compute && i<order.indexOf(FRAMES))throw new IllegalStateException("Frame computation ordered too early for "+id);
                var out=new ClassWriter(input,flags==ClassProcessor.ComputeFlags.COMPUTE_MAXS?ClassWriter.COMPUTE_MAXS:0);
                node.accept(out);bytes=out.toByteArray();
                if(compute)bytes=frames.transformClass(frames.parse(bytes),ClassTransform.transformingMethodBodies((b,e)->b.with(e)));
            }
            if(loading && !selected.isEmpty() && complete.add(name)){
                var done=new ClassProcessor.AfterProcessingContext(type);
                selected.forEach(processor->processor.afterProcessing(done));
            }
            return bytes;
        }finally{
            active.remove(key);
            if(active.isEmpty())reading.remove();
        }
    }
}
