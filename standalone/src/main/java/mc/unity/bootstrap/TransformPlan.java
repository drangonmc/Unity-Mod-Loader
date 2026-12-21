package mc.unity.bootstrap;
import java.io.*;
import java.lang.classfile.*;
import java.util.*;
import java.util.jar.JarFile;
/**
 * One ordered chain per vanilla class. Stages that claim the same member at the same priority are ambiguous.
 */
public final class TransformPlan {
    // A few shape edits still use ASM's tree API, also used by third-party coremods.
    // The tree is only an intermediate form. JDK 25 owns control-flow layout, locals,
    // max stack and all verification frames, using the plan's own class hierarchy.
    static byte[] emit(ClassFile cf,org.objectweb.asm.ClassReader original,org.objectweb.asm.tree.ClassNode node) {
        var raw=new org.objectweb.asm.ClassWriter(original,0);
        node.accept(raw);
        ClassFile emitter=cf.withOptions(ClassFile.StackMapsOption.GENERATE_STACK_MAPS);
        var model=emitter.parse(raw.toByteArray());
        return emitter.transformClass(model,
            ClassTransform.transformingMethodBodies((code,element)->code.with(element)));
    }
    public interface Transform {
        byte[] apply(ClassFile cf, ClassModel model) throws Exception;
    }
    public interface ByteTransform {
        byte[] apply(ClassFile cf, byte[] bytes) throws Exception;
    }
    /** Named phases preserve legacy ordering. Within a phase, lower domain priorities run first. */
    public enum Stage {
        FOUNDATION(0), PLATFORM_ABI(40), LIFECYCLE(50), CONTENT(65), GAMEPLAY(130),
        EXTENSIONS(150), PLUGIN_API(200), WORLD(240), CONNECTION(300), ACCESS(400);
        private final int first;
        Stage(int first){this.first=first;}
        private static Stage forLegacy(int priority){
            if(priority<0)throw new IllegalArgumentException("Negative transform priority "+priority);
            var selected=FOUNDATION;
            for(var stage:values())if(stage.first<=priority)selected=stage;
            return selected;
        }
        private int order(int rank){
            int priority=Math.addExact(first,rank);
            if(rank<0 || forLegacy(priority)!=this)
                throw new IllegalArgumentException("Priority "+rank+" outside transform phase "+this);
            return priority;
        }
    }
    private record Step(Stage stage,int rank,String adapter,String member,ByteTransform transform) {}
    private final Map<String, List<Step>> classes = new TreeMap<>();
    public void add(String target, Stage stage, int rank, String adapter,String member,Transform transform){
        add(target,stage.order(rank),adapter,member,transform);
    }
    public void addBytes(String target, Stage stage, int rank, String adapter,String member,ByteTransform transform){
        addBytes(target,stage.order(rank),adapter,member,transform);
    }
    public void add(String target, int priority, String adapter, String member, Transform transform) {
        addBytes(target, priority, adapter, member, (cf, bytes) -> transform.apply(cf, cf.parse(bytes)));
    }
    public void addBytes(String target, int priority, String adapter, String member, ByteTransform transform) {
        if(target.isBlank() || target.startsWith("/") || target.endsWith("/") || target.contains("//") ||
                target.indexOf('.')>=0 || target.indexOf('\\')>=0 || adapter.isBlank() || member.isBlank())
            throw new IllegalArgumentException("Invalid transform target "+target+"."+member);
        var phase=Stage.forLegacy(priority);
        int rank=priority-phase.first;
        var steps = classes.computeIfAbsent(target, k -> new ArrayList<>());
        if (steps.stream().anyMatch(s
                -> s.stage==phase && s.rank==rank
                    && (s.member.equals(member) || s.member.equals("*") || member.equals("*"))))
            throw new IllegalArgumentException(
                "Conflicting transform at " + target + "." + member + " priority " + priority);
        steps.add(new Step(phase,rank,adapter,member,Objects.requireNonNull(transform)));
    }
    Map<String, byte[]> build(JarFile original, ClassFile cf) throws Exception {
        return build(original,cf,null);
    }
    Map<String,byte[]> build(JarFile original,ClassFile cf,ClassLoader domain)throws Exception{
        var inputs = new LinkedHashMap<String, byte[]>();
        for (var name : classes.keySet()) {
            var entry = original.getJarEntry(name + ".class");
            if (entry == null)
                throw new IOException("Missing original class " + name);
            try (var in = original.getInputStream(entry)) {
                inputs.put(name, in.readAllBytes());
            }
        }
        return buildFrom(inputs,cf,domain);
    }
    public Map<String, byte[]> buildFrom(Map<String, byte[]> inputs, ClassFile cf) throws Exception {
        return buildFrom(inputs,cf,null);
    }
    public Map<String,byte[]> buildFrom(Map<String,byte[]> inputs,ClassFile cf,ClassLoader domain)throws Exception{
        Map<String, byte[]> result = new LinkedHashMap<>();
        for (var group : classes.entrySet()) {
            byte[] bytes = Objects.requireNonNull(inputs.get(group.getKey()), group.getKey());
            group.getValue().sort(Comparator.comparing(Step::stage).thenComparingInt(Step::rank)
                    .thenComparing(Step::adapter)
                    .thenComparing(Step::member));
            for (var step : group.getValue()) {
                try {
                    bytes = step.transform.apply(cf, bytes);
                } catch (Exception e) {
                    throw new IOException(
                        step.stage + "/" + step.rank + " " + step.adapter + " transformation failed for " + group.getKey() + "." + step.member, e);
                }
            }
            result.put(group.getKey(), bytes);
        }
        if(Boolean.getBoolean("mc.unity.verifyPatches")){
            // Parents can be changed by another plan entry. Verify only against the complete output graph.
            var verifier=cf;
            if(domain!=null){
                var graph=ClassHierarchyResolver.ofResourceParsing(desc->{
                    String d=desc.descriptorString();
                    if(!d.startsWith("L"))return null;
                    String path=d.substring(1,d.length()-1);
                    var bytes=result.get(path);
                    return bytes==null?domain.getResourceAsStream(path+".class"):new ByteArrayInputStream(bytes);
                });
                verifier=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(graph.cached()));
            }
            for(var entry:result.entrySet())verify(verifier,entry.getKey(),entry.getValue());
        }
        return result;
    }
    public static void verify(ClassFile cf,String name,byte[] bytes)throws IOException {
        var parsed=cf.parse(bytes);
        if(!parsed.thisClass().asInternalName().equals(name))
            throw new IOException("Unexpected patch target "+name);
        var names=new HashSet<String>();
        for(var method:parsed.methods()) {
            String id=method.methodName().stringValue()+method.methodType().stringValue();
            if(!names.add(id))throw new IOException("Duplicate transformed method "+name+"."+id);
        }
        names.clear();
        for(var field:parsed.fields()) {
            String id=field.fieldName().stringValue()+":"+field.fieldType().stringValue();
            if(!names.add(id))throw new IOException("Duplicate transformed field "+name+"."+id);
        }
        var failures=cf.verify(bytes);
        if(!failures.isEmpty()){
            var error=new IOException("Bytecode verification failed for "+name,failures.getFirst());
            failures.stream().skip(1).forEach(error::addSuppressed);
            throw error;
        }
    }
    /** Keep the class header and both enclosing/self InnerClasses metadata in agreement. */
    public void exposeNested(String type,String adapter){
        int separator=type.lastIndexOf('$');
        if(separator<0)throw new IllegalArgumentException("Expected member class "+type);
        for(String owner:List.of(type,type.substring(0,separator))){
            add(owner,Stage.PLATFORM_ABI,3,adapter,"public nested type "+type,(cf,m)->{
                int[] matches={0};
                var bytes=cf.transformClass(m,(b,e)->{
                    if(e instanceof AccessFlags flags && owner.equals(type))b.withFlags(publicFlags(flags.flagsMask()));
                    else if(e instanceof java.lang.classfile.attribute.InnerClassesAttribute attr){
                        var entries=new ArrayList<java.lang.classfile.attribute.InnerClassInfo>();
                        for(var row:attr.classes()){
                            if(row.innerClass().asInternalName().equals(type)){
                                matches[0]++;
                                entries.add(java.lang.classfile.attribute.InnerClassInfo.of(row.innerClass().asSymbol(),
                                    row.outerClass().map(c->c.asSymbol()),row.innerName().map(n->n.stringValue()),publicFlags(row.flagsMask())));
                            }else entries.add(row);
                        }
                        b.with(java.lang.classfile.attribute.InnerClassesAttribute.of(entries));
                    }else b.with(e);
                });
                if(matches[0]!=1)throw new IOException("Missing nested access metadata for "+type+" in "+owner);
                return bytes;
            });
        }
    }
    private static int publicFlags(int flags){
        return (flags & ~(ClassFile.ACC_PRIVATE|ClassFile.ACC_PROTECTED))|ClassFile.ACC_PUBLIC;
    }
}
