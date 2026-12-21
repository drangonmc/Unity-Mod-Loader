import java.lang.classfile.*;
import java.lang.constant.*;
import java.nio.file.*;
import java.util.*;
import java.net.*;
import java.io.*;
import static java.lang.constant.ConstantDescs.*;

/** Generate forwarding methods from the pinned Bukkit interface, retaining covariant bridge descriptors. */
class FacadeBuild {
    static final ClassFile CF=ClassFile.of();
    static ClassModel model(ClassLoader files,ClassDesc type) throws IOException {
        String path=type.descriptorString().substring(1,type.descriptorString().length()-1)+".class";
        try(var in=files.getResourceAsStream(path)) {if(in==null)throw new FileNotFoundException(path);return CF.parse(in.readAllBytes());}
    }
    static void methods(ClassLoader files,ClassDesc iface,Map<String,MethodModel> out,Set<ClassDesc> seen)throws IOException{
        if(!seen.add(iface))return;
        var m=model(files,iface);
        for(var method:m.methods())
            if(method.flags().has(java.lang.reflect.AccessFlag.PUBLIC) && !method.flags().has(java.lang.reflect.AccessFlag.STATIC))
                out.putIfAbsent(method.methodName().stringValue()+method.methodType().stringValue(),method);
        for(var parent:m.interfaces())methods(files,parent.asSymbol(),out,seen);
    }
    static void build(Path classes,ClassLoader files,String target,String parent,String iface,String game)throws IOException {
        var owner=ClassDesc.of(target);var base=ClassDesc.of(parent);var api=ClassDesc.of(iface);
        var ct=MethodTypeDesc.of(CD_void,api,ClassDesc.of(game));
        var all=new TreeMap<String,MethodModel>();
        methods(files,api,all,new HashSet<>());
        for(var m:model(files,base).methods())if(!m.flags().has(java.lang.reflect.AccessFlag.ABSTRACT))
            all.remove(m.methodName().stringValue()+m.methodType().stringValue());
        byte[] bytes=CF.build(owner,b->{
            b.withFlags(ClassFile.ACC_PUBLIC|ClassFile.ACC_FINAL|ClassFile.ACC_SUPER).withSuperclass(base).withInterfaceSymbols(api);
            boolean server=target.equals("org.bukkit.craftbukkit.CraftServer");
            var map=ClassDesc.of("java.util.Map");
            if(server)b.withField("worlds",map,ClassFile.ACC_PRIVATE|ClassFile.ACC_FINAL);
            b.withMethodBody("<init>",ct,ClassFile.ACC_PUBLIC,c->{
                c.aload(0).aload(1).aload(2).invokespecial(base,"<init>",ct);
                if(server)c.aload(0).aload(0).getfield(base,"worldsByName",map).putfield(owner,"worlds",map);
                c.return_();
            });
            for(var m:all.values()){
                if(!m.flags().has(java.lang.reflect.AccessFlag.ABSTRACT))continue;
                var name=m.methodName().stringValue();var desc=m.methodTypeSymbol();
                b.withMethodBody(name,desc,ClassFile.ACC_PUBLIC,c->{
                    c.aload(0).getfield(base,"view",api);
                    int slot=1;
                    for(var arg:desc.parameterList()){var kind=TypeKind.from(arg);c.loadLocal(kind,slot);slot+=kind.slotSize();}
                    c.invokeinterface(api,name,desc).return_(TypeKind.from(desc.returnType()));
                });
            }
        });
        Path path=classes.resolve(target.replace('.','/')+".class");Files.createDirectories(path.getParent());Files.write(path,bytes);
    }
    static void blockData(Path classes,ClassLoader files) throws IOException {
        var craft=ClassDesc.of("org.bukkit.craftbukkit.block.data.CraftBlockData");
        var parent=ClassDesc.of("mc.unity.plugins.BlockDataFacade");
        var api=ClassDesc.of("org.bukkit.block.data.BlockData");
        var state=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
        var ctor=MethodTypeDesc.of(CD_void,api,state);
        for(String[] names:new String[][]{
                {craft.displayName(),"org.bukkit.block.data.BlockData"},
                {"CraftBeehive","org.bukkit.block.data.type.Beehive"},{"CraftStairs","org.bukkit.block.data.type.Stairs"},
                {"CraftSlab","org.bukkit.block.data.type.Slab"},{"CraftChest","org.bukkit.block.data.type.Chest"},
                {"CraftDispenser","org.bukkit.block.data.type.Dispenser"},{"CraftWaterlogged","org.bukkit.block.data.Waterlogged"},
                {"CraftLevelled","org.bukkit.block.data.Levelled"}}){
            boolean root=names[0].equals("CraftBlockData");
            var target=root?craft:ClassDesc.of("org.bukkit.craftbukkit.block.impl."+names[0]);
            var iface=ClassDesc.of(names[1]);
            var methods=new TreeMap<String,MethodModel>();methods(files,iface,methods,new HashSet<>());
            byte[] bytes=CF.build(target,b->{
                b.withFlags(ClassFile.ACC_PUBLIC|ClassFile.ACC_SUPER).withSuperclass(root?parent:craft).withInterfaceSymbols(iface);
                b.withMethodBody("<init>",ctor,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2).invokespecial(root?parent:craft,"<init>",ctor).return_());
                if(root)b.withMethodBody("createData",MethodTypeDesc.of(craft,state),ClassFile.ACC_PUBLIC|ClassFile.ACC_STATIC,
                    c->c.aload(0).invokestatic(parent,"create",MethodTypeDesc.of(api,state)).checkcast(craft).areturn());
                for(var method:methods.values()){
                    if(!method.flags().has(java.lang.reflect.AccessFlag.ABSTRACT))continue;
                    var name=method.methodName().stringValue();var desc=method.methodTypeSymbol();
                    b.withMethodBody(name,desc,ClassFile.ACC_PUBLIC,c->{
                        c.aload(0).getfield(parent,"view",api).checkcast(iface);
                        int slot=1;for(var arg:desc.parameterList()){var k=TypeKind.from(arg);c.loadLocal(k,slot);slot+=k.slotSize();}
                        c.invokeinterface(iface,name,desc).return_(TypeKind.from(desc.returnType()));
                    });
                }
            });
            Path out=classes.resolve(target.descriptorString().substring(1,target.descriptorString().length()-1)+".class");
            Files.createDirectories(out.getParent());Files.write(out,bytes);
        }
    }
    static void liveBlock(Path classes,ClassLoader files)throws IOException {
        var api=ClassDesc.of("org.bukkit.block.Block");
        var base=ClassDesc.of("mc.unity.plugins.BlockFacade");
        var target=ClassDesc.of("org.bukkit.craftbukkit.block.CraftBlock");
        var ct=MethodTypeDesc.of(CD_void,ClassDesc.of("mc.unity.plugins.BlockViews"),
            ClassDesc.of("net.minecraft.server.level.ServerLevel"),ClassDesc.of("net.minecraft.core.BlockPos"));
        var missing=new TreeMap<String,MethodModel>();
        methods(files,api,missing,new HashSet<>());
        for(var m:model(files,base).methods())missing.remove(m.methodName().stringValue()+m.methodType().stringValue());
        var bytes=CF.build(target,b->{
            b.withFlags(ClassFile.ACC_PUBLIC|ClassFile.ACC_FINAL|ClassFile.ACC_SUPER).withSuperclass(base);
            b.withMethodBody("<init>",ct,ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2).aload(3)
                .invokespecial(base,"<init>",ct).return_());
            for(var method:missing.values()){
                if(!method.flags().has(java.lang.reflect.AccessFlag.ABSTRACT))continue;
                String name=method.methodName().stringValue();
                b.withMethodBody(name,method.methodTypeSymbol(),ClassFile.ACC_PUBLIC,c->c.ldc("Block").ldc(name)
                    .invokestatic(ClassDesc.of("mc.unity.plugins.Views"),"unsupported",
                        MethodTypeDesc.of(ClassDesc.of("java.lang.UnsupportedOperationException"),CD_String,CD_String)).athrow());
            }
        });
        var file=classes.resolve("org/bukkit/craftbukkit/block/CraftBlock.class");
        Files.createDirectories(file.getParent());Files.write(file,bytes);
    }
    public static void main(String[] args)throws Exception{
        Path classes=Path.of(args[0]);var urls=new ArrayList<URL>();urls.add(classes.toUri().toURL());
        for(var s:Files.readAllLines(Path.of(args[1])))urls.add(Path.of(s).toUri().toURL());
        try(var files=new URLClassLoader(urls.toArray(URL[]::new),ClassLoader.getPlatformClassLoader())){
            liveBlock(classes,files);
            blockData(classes,files);
            build(classes,files,"org.bukkit.craftbukkit.CraftWorld","mc.unity.plugins.WorldFacade","mc.unity.plugins.NativeWorldView","net.minecraft.server.level.ServerLevel");
            build(classes,files,"org.bukkit.craftbukkit.CraftServer","mc.unity.plugins.ServerFacade","org.bukkit.Server","net.minecraft.server.MinecraftServer");
            build(classes,files,"org.bukkit.craftbukkit.entity.CraftPlayer","org.bukkit.craftbukkit.entity.CraftHumanEntity","org.bukkit.entity.Player","net.minecraft.server.level.ServerPlayer");
        }
    }
}
