package mc.unity.mixin;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.function.BiFunction;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.transformer.*;
import org.spongepowered.asm.service.*;

public final class UnityMixinService
    extends MixinServiceAbstract implements IClassProvider, IClassBytecodeProvider, IClassTracker, ITransformerProvider {
    private static UnityMixinService service;
    private Map<String, byte[]> sideConfigs = Map.of();

    // A common config may list a renderer or data-generator mixin. Omit it only if every target is
    // unavailable in this runtime and belongs to the corresponding side-specific namespace.
    private String inheritedPackage(com.google.gson.JsonObject config,Set<String> chain)throws IOException{
        if(config.has("package"))return config.get("package").getAsString();
        if(!config.has("parent"))return "";
        String parent=config.get("parent").getAsString();
        if(parent.startsWith("/") || parent.contains("..") || parent.contains("\\") || !chain.add(parent) || chain.size()>64)
            throw new IOException("Invalid or cyclic mixin parent "+parent);
        try(var stream=getResourceAsStream(parent)){
            if(stream==null)throw new FileNotFoundException(parent);
            var next=com.google.gson.JsonParser.parseReader(new InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            return inheritedPackage(next,chain);
        }
    }
    private static String targetName(Object target){
        if(target instanceof Type type)return type.getInternalName();
        var text=target.toString().replace('.','/');
        return text.startsWith("L") && text.endsWith(";") ? text.substring(1,text.length()-1) : text;
    }
    private void prepareSideConfigs(List<String> names, boolean client) throws IOException, ClassNotFoundException {
        var overrides = new HashMap<String, byte[]>();
        for (String name : names) {
            try (var in = getResourceAsStream(name)) {
                if (in == null) throw new FileNotFoundException(name);
                var config = com.google.gson.JsonParser.parseReader(new InputStreamReader(in,
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();

                String prefix=inheritedPackage(config,new HashSet<>(Set.of(name)));
                boolean changed = false;
                for(String section:List.of("mixins",client?"client":"server")){
                    var list=config.getAsJsonArray(section);if(list==null)continue;
                    for (var iterator = list.iterator(); iterator.hasNext();) {
                    var mixinName = (prefix.isEmpty() ? "" : prefix + ".") + iterator.next().getAsString();
                    var node = getClassNode(mixinName, false, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
                    if (node.invisibleAnnotations == null) continue;
                    for (var ann : node.invisibleAnnotations) {
                        if (ann.values == null || !ann.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) continue;
                        var targets = new ArrayList<String>();
                        for (int i = 0; i < ann.values.size(); i += 2) {
                            var key = ann.values.get(i);
                            if (key.equals("value") || key.equals("targets"))
                                for (var t : (List<?>) ann.values.get(i+1))
                                    targets.add(targetName(t));
                        }
                        boolean optional=onlyOptionalInjections(node);
                        if (!targets.isEmpty() && targets.stream().allMatch(t ->
                            ((!client && (t.startsWith("net/minecraft/client/") || t.startsWith("com/mojang/blaze3d/"))) || t.startsWith("net/neoforged/neoforge/data/") || optional)
                            && getClass().getClassLoader().getResource(t + ".class") == null)) {
                            iterator.remove();
                            changed = true;
                            System.out.println("[Unity] Omitted inactive mixin "+mixinName+" for absent targets " + targets);
                        }
                    }
                }
                }
                if (changed) overrides.put(name, config.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        sideConfigs = Map.copyOf(overrides);
    }
    private static boolean onlyOptionalInjections(ClassNode node){
        if(!node.fields.isEmpty() || !node.interfaces.isEmpty())return false;
        boolean any=false;
        for(var method:node.methods){
            if(method.name.equals("<init>"))continue;
            boolean helper=method.invisibleAnnotations!=null && method.invisibleAnnotations.stream().anyMatch(a->a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;"))
                || method.visibleAnnotations!=null && method.visibleAnnotations.stream().anyMatch(a->a.desc.equals("Lorg/spongepowered/asm/mixin/Unique;"));
            if((method.access&Opcodes.ACC_PRIVATE)!=0 && (helper || (method.access&Opcodes.ACC_SYNTHETIC)!=0) &&
                (method.visibleAnnotations==null || method.visibleAnnotations.stream().noneMatch(a->a.desc.contains("/injection/"))))continue;
            if(method.visibleAnnotations==null || method.visibleAnnotations.size()!=1)return false;
            var ann=method.visibleAnnotations.getFirst();
            if(!Set.of("Lorg/spongepowered/asm/mixin/injection/Inject;","Lorg/spongepowered/asm/mixin/injection/Redirect;").contains(ann.desc) || ann.values==null)return false;
            boolean optional=false;
            for(int i=0;i<ann.values.size();i+=2)if(ann.values.get(i).equals("require") && Integer.valueOf(0).equals(ann.values.get(i+1)))optional=true;
            if(!optional)return false;
            any=true;
        }
        return any;
    }
    public UnityMixinService() {
        service = this;
    }
    public String getName() {
        return "Unity";
    }
    public boolean isValid() {
        return true;
    }
    public MixinEnvironment.Phase getInitialPhase() {
        return MixinEnvironment.Phase.DEFAULT;
    }
    public IClassProvider getClassProvider() {
        return this;
    }
    public IClassBytecodeProvider getBytecodeProvider() {
        return this;
    }
    private final ClassLoader domain=getClass().getClassLoader();
    private final Set<String> excluded=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.lang.invoke.MethodHandle raw=operation("rawMixinInput",byte[].class,String.class);
    private final java.lang.invoke.MethodHandle before=operation("beforeMixins",byte[].class,String.class,byte[].class);
    private final java.lang.invoke.MethodHandle sided=operation("sideView",byte[].class,String.class,byte[].class);
    private final java.lang.invoke.MethodHandle loaded=operation("alreadyDefined",boolean.class,String.class);
    private final java.lang.invoke.MethodHandle invalid=operation("invalidMixin",void.class,String.class);
    private java.lang.invoke.MethodHandle operation(String name,Class<?> result,Class<?>... params) {
        try { return java.lang.invoke.MethodHandles.publicLookup().findVirtual(domain.getClass(),name,
                  java.lang.invoke.MethodType.methodType(result,params)).bindTo(domain); }
        catch(ReflectiveOperationException e){throw new IllegalStateException("Unity Mixin service: "+name,e);}
    }
    private final ILegacyClassTransformer unity=new ILegacyClassTransformer() {
        public String getName(){return "mc.unity.bootstrap.GameLoader";}
        public boolean isDelegationExcluded(){return false;}
        public byte[] transformClassBytes(String name,String mapped,byte[] bytes){
            try{return (byte[])before.invokeExact(mapped,bytes);}
            catch(RuntimeException|Error e){throw e;}catch(Throwable e){throw new IllegalStateException(e);}
        }
    };
    public IClassTracker getClassTracker(){return this;}
    public ITransformerProvider getTransformerProvider(){return this;}
    public void registerInvalidClass(String name){
        try{invalid.invokeExact(name);}catch(Throwable e){throw new IllegalStateException(e);}
    }
    public boolean isClassLoaded(String name){
        try{return (boolean)loaded.invokeExact(name.replace('/','.'));}catch(Throwable e){throw new IllegalStateException(e);}
    }
    public String getClassRestrictions(String name){return "";}
    public Collection<ITransformer> getTransformers(){return List.of(unity);}
    public Collection<ITransformer> getDelegatedTransformers(){return excluded.contains(unity.getName())?List.of():getTransformers();}
    public void addTransformerExclusion(String name){excluded.add(name);}
    public IMixinAuditTrail getAuditTrail() {
        return null;
    }
    public IFeatureValidator getFeatureValidator() {
        return IFeatureValidator.ALLOW_ALL;
    }
    public IAdviceProvider getAdviceProvider() {
        return null;
    }
    public Collection<String> getPlatformAgents() {
        return List.of();
    }
    public IContainerHandle getPrimaryContainer() {
        return new ContainerHandleVirtual("Unity");
    }
    public URL[] getClassPath() {
        return ((URLClassLoader) getClass().getClassLoader()).getURLs();
    }
    public Class<?> findClass(String name) throws ClassNotFoundException {
        return findClass(name, false);
    }
    public Class<?> findClass(String name, boolean init) throws ClassNotFoundException {
        return Class.forName(name, init, getClass().getClassLoader());
    }
    public Class<?> findAgentClass(String name, boolean init) throws ClassNotFoundException {
        return findClass(name, init);
    }
    public InputStream getResourceAsStream(String name) {
        var override = sideConfigs.get(name);
        return override != null ? new ByteArrayInputStream(override) : getClass().getClassLoader().getResourceAsStream(name);
    }
    public ClassNode getClassNode(String name) throws IOException, ClassNotFoundException {
        return getClassNode(name, true, 0);
    }
    public ClassNode getClassNode(String name, boolean transform) throws IOException, ClassNotFoundException {
        return getClassNode(name, transform, 0);
    }
    public ClassNode getClassNode(String name, boolean transform, int flags)
        throws IOException, ClassNotFoundException {
        try {
            byte[] bytes=(byte[])raw.invokeExact(name);
            if(bytes==null)throw new ClassNotFoundException(name);
            if(transform && !excluded.contains(unity.getName()))bytes=unity.transformClassBytes(name,name,bytes);
            else bytes=(byte[])sided.invokeExact(name,bytes);
            var node=new ClassNode();
            new ClassReader(bytes).accept(node,flags);
            return node;
        } catch(RuntimeException|Error|ClassNotFoundException|IOException e){throw e;}
        catch(Throwable e){throw new IOException(name,e);}
    }
    public static void finish() {
        if (org.spongepowered.asm.service.MixinService.getGlobalPropertyService()
                instanceof PropertiesService props)
            props.clear();
        service = null;
    }
    public static BiFunction<String, byte[], byte[]> start(List<String> configs, boolean client) throws Exception {
        MixinBootstrap.init();
        MixinEnvironment.getDefaultEnvironment().setSide(
            client ? MixinEnvironment.Side.CLIENT : MixinEnvironment.Side.SERVER);
        service.prepareSideConfigs(configs, client);
        for (String c : configs) Mixins.addConfiguration(c);
        var transformer = service.getInternal(IMixinTransformerFactory.class).createTransformer();
        com.llamalad7.mixinextras.MixinExtrasBootstrap.init();
        return (name, bytes) -> bytes == null ? transformer.generateClass(MixinEnvironment.getCurrentEnvironment(), name)
                                              : transformer.transformClassBytes(name, name, bytes);
    }
}
