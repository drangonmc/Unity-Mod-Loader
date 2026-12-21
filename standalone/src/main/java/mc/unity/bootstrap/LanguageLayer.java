package mc.unity.bootstrap;

import java.io.*;
import java.lang.module.*;
import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/** Give language providers the named target modules while keeping class definition in GameLoader. */
final class LanguageLayer {
    final ModuleLayer layer;
    final Map<String,JarFile> modules;
    private LanguageLayer(ModuleLayer layer,Map<String,JarFile> modules){this.layer=layer;this.modules=Map.copyOf(modules);}

    static LanguageLayer create(GameLoader loader, Map<Path,String> requested, Map<Path,JarFile> mounted,
                                Map<String,List<JarFile>> resources) throws IOException {
        var jars=new TreeMap<String,JarFile>();
        var packages=new HashMap<JarFile,Set<String>>();
        for(var entry:requested.entrySet()){
            var jar=mounted.get(entry.getKey());
            if(jar==null)continue;
            if(jars.putIfAbsent(entry.getValue(),jar)!=null)throw new IOException("Duplicate language module "+entry.getValue());
            packages.put(jar,new HashSet<>());
        }
        var refs=new HashMap<String,ModuleReference>();
        var owners=new HashMap<String,JarFile>();
        if(!jars.isEmpty())for(var entry:resources.entrySet()){
            String path=entry.getKey();
            if(!path.endsWith(".class") || path.startsWith("META-INF/") || path.equals("module-info.class"))continue;
            var jar=entry.getValue().getFirst();int slash=path.lastIndexOf('/');
            if(slash<0){if(packages.containsKey(jar))throw new IOException("Unnamed package in language module "+jar.getName());continue;}
            String pkg=path.substring(0,slash).replace('/','.');
            var prior=owners.putIfAbsent(pkg,jar);
            if(prior!=null && prior!=jar && (packages.containsKey(prior)||packages.containsKey(jar)))
                throw new IOException("Split language module package "+pkg+" in "+prior.getName()+" and "+jar.getName());
            if(packages.containsKey(jar))packages.get(jar).add(pkg);
        }
        for(var entry:jars.entrySet()){
            String name=entry.getKey();JarFile jar=entry.getValue();
            var descriptorEntry=jar.getJarEntry("module-info.class");
            ModuleDescriptor descriptor;
            if(descriptorEntry==null){
                var builder=ModuleDescriptor.newAutomaticModule(name).packages(packages.get(jar));
                String service="net.neoforged.neoforgespi.language.IModLanguageLoader";
                var declaration=jar.getJarEntry("META-INF/services/"+service);
                if(declaration!=null)try(var reader=new BufferedReader(new InputStreamReader(jar.getInputStream(declaration),java.nio.charset.StandardCharsets.UTF_8))){
                    var implementations=reader.lines().map(line->line.split("#",2)[0].strip()).filter(line->!line.isEmpty()).distinct().toList();
                    if(!implementations.isEmpty())builder.provides(service,implementations);
                }
                descriptor=builder.build();
            }
            else try(var in=jar.getInputStream(descriptorEntry)){descriptor=ModuleDescriptor.read(in,()->packages.get(jar));}
            if(!descriptor.name().equals(name))throw new IOException("FML file ID "+name+" differs from declared module "+descriptor.name());
            for(String pkg:descriptor.packages()) if(loader.getDefinedPackage(pkg)!=null)
                throw new IOException("Language module "+name+" package already defined: "+pkg);
            refs.put(name,new ModuleReference(descriptor,Path.of(jar.getName()).toUri()){
                public ModuleReader open(){return new ModuleReader(){
                    public Optional<URI> find(String path)throws IOException{
                        if(jar.getJarEntry(path)==null)return Optional.empty();
                        try{return Optional.of(URI.create("jar:"+location().orElseThrow().toASCIIString()+"!"+new URI(null,null,"/"+path,null).toASCIIString()));}
                        catch(java.net.URISyntaxException ex){throw new IOException(ex);}
                    }
                    public Optional<InputStream> open(String path)throws IOException{
                        var member=jar.getJarEntry(path);return member==null?Optional.empty():Optional.of(jar.getInputStream(member));
                    }
                    public Stream<String> list(){return jar.versionedStream().map(java.util.jar.JarEntry::getName);}
                    public void close(){} // Archive lifetime belongs to GameLoader.
                };}
            });
        }
        var parent=ModuleLayer.boot();
        if(refs.isEmpty())return new LanguageLayer(parent,jars);
        var finder=new ModuleFinder(){
            public Optional<ModuleReference> find(String name){return Optional.ofNullable(refs.get(name));}
            public Set<ModuleReference> findAll(){return Set.copyOf(refs.values());}
        };
        try{
            var config=parent.configuration().resolve(finder,ModuleFinder.of(),refs.keySet());
            var layer=ModuleLayer.defineModules(config,List.of(parent),n->loader).layer();
            return new LanguageLayer(layer,jars);
        }catch(FindException|ResolutionException|LayerInstantiationException ex){
            throw new IOException("Resolving language modules "+refs.keySet(),ex);
        }
    }
}
