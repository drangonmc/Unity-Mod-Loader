package mc.unity.bootstrap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.synchronization.SuggestionProviders;

/**
 * Exercise real Brigadier parsing and suggestions without starting a client.
 * Only the live player lookup in the isolated copy is stubbed; getSource returns null.
 * The sentinel provider fails if the caller's incompatible client source leaks through.
 */
public final class ClientApiCheck {
    private static final class Isolated extends ClassLoader {
        Isolated(){super(ClientApiCheck.class.getClassLoader());}
        Class<?> define(String name, byte[] bytes){return defineClass(name,bytes,0,bytes.length);}
    }
    private static byte[] read(JarFile jar,String name) throws Exception {
        try(var in=jar.getInputStream(jar.getJarEntry(name))){return in.readAllBytes();}
    }
    private static void check(boolean result,String reason){if(!result)throw new AssertionError(reason);}
    @SuppressWarnings({"unchecked","rawtypes"})
    private static void commands(JarFile jar,String platform) throws Exception {
        var cf=ClassFile.of();
        String path=platform+"/client/ClientCommandHandler";
        byte[] original=read(jar,path+".class");
        var model=cf.parse(original);
        int[] replaced={0};
        byte[] isolated=cf.transformClass(model,(builder,member)->{
            if(member instanceof MethodModel m && m.methodName().equalsString("getSource")){
                replaced[0]++;
                builder.withMethodBody("getSource",m.methodTypeSymbol(),m.flags().flagsMask(),code->code.aconst_null().areturn());
            }else builder.with(member);
        });
        check(replaced[0]==1,"Missing source supplier");
        var type=new Isolated().define(path.replace('/','.'),isolated);
        var commandTree=new CommandDispatcher<CommandSourceStack>();
        SuggestionProvider<CommandSourceStack> provider=(context,builder)->{
            CommandSourceStack source=context.getSource();
            check(source==null,"Unsafe command source");
            return builder.suggest("from-client").buildFuture();
        };
        commandTree.register(LiteralArgumentBuilder.<CommandSourceStack>literal("local").then(
            RequiredArgumentBuilder.<CommandSourceStack,String>argument("name",StringArgumentType.word()).suggests(provider)));
        var field=type.getDeclaredField("commands");field.setAccessible(true);field.set(null,commandTree);
        var adapter=Arrays.stream(type.getDeclaredMethods()).filter(m->Modifier.isStatic(m.getModifiers())
            && m.getReturnType()==SuggestionProvider.class && Arrays.equals(m.getParameterTypes(),new Class<?>[]{SuggestionProvider.class})).findFirst().orElseThrow();
        adapter.setAccessible(true);
        var mapped=(SuggestionProvider<Object>)adapter.invoke(null,provider);
        check(mapped!=(Object)provider,"Custom provider was passed straight through");
        var builtIn=(SuggestionProvider<?>)adapter.invoke(null,SuggestionProviders.AVAILABLE_SOUNDS);
        check(builtIn==SuggestionProviders.getProvider(SuggestionProviders.getName(SuggestionProviders.AVAILABLE_SOUNDS)),"Registered provider remap");
        var external=new CommandDispatcher<Object>();
        external.register(LiteralArgumentBuilder.<Object>literal("local").then(
            RequiredArgumentBuilder.<Object,String>argument("name",StringArgumentType.word()).suggests(mapped)));
        var suggestions=external.getCompletionSuggestions(external.parse("local ",new Object())).join().getList();
        check(suggestions.size()==1 && suggestions.getFirst().getText().equals("from-client"),"Custom suggestion round trip");
        var shared=new CommandDispatcher<Object>();
        var node=shared.register(LiteralArgumentBuilder.literal("root"));
        shared.register(LiteralArgumentBuilder.literal("alias").redirect(node));
        var copy=new CommandDispatcher<Object>();
        var copier=type.getDeclaredMethod("copy",com.mojang.brigadier.tree.CommandNode.class,com.mojang.brigadier.tree.CommandNode.class);
        copier.setAccessible(true);copier.invoke(null,shared.getRoot(),copy.getRoot());
        check(copy.getRoot().getChild("alias").getRedirect()==copy.getRoot().getChild("root") && node!=copy.getRoot().getChild("root"),"Redirect retained old command tree");
        System.out.println("PASS "+platform+" command suggestions, registered provider, redirect identity");
    }
    private static void renderPriority(JarFile client) throws Exception {
        String target="net/minecraft/client/gui/Gui";
        var plan=new TransformPlan();
        LifecyclePatches.add(plan,true);
        // Isolate this one target, keeping every production patch that participates on it.
        var field=TransformPlan.class.getDeclaredField("classes");
        field.setAccessible(true);
        ((Map<?,?>)field.get(plan)).keySet().removeIf(key->!target.equals(key));
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
            ClassHierarchyResolver.ofResourceParsing(ClientApiCheck.class.getClassLoader())));
        byte[] patched=plan.build(client,cf).get(target);
        var body=cf.parse(patched).methods().stream().filter(m->m.methodName().equalsString("extractRenderState")
            && m.methodType().equalsString("(Lnet/minecraft/client/DeltaTracker;ZZ)V")).findFirst().orElseThrow().code().orElseThrow();
        var positions=new IdentityHashMap<Label,Integer>();
        var elements=body.elementList();
        for(int i=0;i<elements.size();i++)if(elements.get(i) instanceof LabelTarget label)positions.put(label.label(),i);
        int hits=0;
        for(int i=0;i<elements.size();i++)if(elements.get(i) instanceof InvokeInstruction op &&
                op.name().equalsString("extractRenderStateWithTooltipAndSubtitles")) {
            int at=i;
            var handlers=body.exceptionHandlers().stream()
                .filter(h->positions.get(h.tryStart())<=at && at<positions.get(h.tryEnd())).toList();
            check(handlers.size()>=2 && handlers.getFirst().catchType().isEmpty(),"Original render handler shadows cleanup");
            int pos=positions.get(handlers.getFirst().handler());
            var hook=elements.subList(pos,elements.size()).stream().filter(InvokeInstruction.class::isInstance)
                .map(InvokeInstruction.class::cast).findFirst().orElseThrow();
            check(hook.name().equalsString("abort"),"Missing render abort");
            hits++;
        }
        check(hits==1,"Changed render invocation count");
        System.out.println("PASS screen render cleanup precedes vanilla handler");
    }
    private static void modelPaths(JarFile engine)throws Exception {
        var cf=ClassFile.of();
        var model=cf.parse(read(engine,"mc/unity/client/ClientSurface.class"));
        var calls=model.methods().stream().filter(m->m.methodName().equalsString("collect")).findFirst().orElseThrow()
            .code().orElseThrow().elementStream().filter(InvokeInstruction.class::isInstance)
            .map(InvokeInstruction.class::cast).map(i->i.name().stringValue()).toList();
        var snapshot=model.methods().stream().filter(m->m.methodName().equalsString("modelData")).findFirst().orElseThrow()
            .code().orElseThrow().elementStream().filter(InvokeInstruction.class::isInstance)
            .map(InvokeInstruction.class::cast).map(i->i.name().stringValue()).toList();
        check(calls.contains("modelData") && calls.contains("collectParts") && !calls.contains("getBlockEntity") &&
              !snapshot.contains("getBlockEntity") && snapshot.contains("getAtOrEmpty") && snapshot.contains("getModelData"),
            "Both collection entry points must use the client model-data snapshot");
        var layer=cf.parse(read(engine,"mc/unity/api/client/BlockRenderLayers$LayerModel.class"));
        for(var name:List.of("collectParts","particleMaterial")){
            var arities=new TreeSet<Integer>();
            for(var m:layer.methods())if(m.methodName().equalsString(name))arities.add(m.methodTypeSymbol().parameterCount());
            check(arities.equals(name.equals("collectParts") ? Set.of(2,3,5) : Set.of(0,1,3)),"Missing contextual "+name);
        }
        System.out.println("PASS model snapshot query and Forge/NeoForge wrapper descriptors");
    }
    public static void main(String[] args) throws Exception {
        try(var jar=new JarFile(args[0]);var client=new JarFile(args[1])){
            commands(jar,"net/minecraftforge");
            commands(jar,"net/neoforged/neoforge");
            renderPriority(client);
            modelPaths(jar);
        }
    }
}
