package qa.fabric69;

import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import io.netty.buffer.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.server.packs.resources.PreparableReloadListener.*;
import net.minecraft.world.InteractionResult;

/** Compile once against the official loader and modules, execute with each class path independently. */
public final class FabricApiParity {
    private static final List<String> results=new ArrayList<>();

    public static final class ConstructorTarget {
        public final int value;
        public ConstructorTarget(int value){this.value=value;}
    }
    public static final class BadField {
        public Runnable task=()->{};
    }
    private static void check(String name,boolean ok){
        if(!ok)throw new AssertionError(name);
        results.add(name);
    }
    private static void buffers() {
        check("empty",FriendlyByteBufs.empty()==FriendlyByteBufs.empty() && FriendlyByteBufs.empty().capacity()==0);
        ByteBuf output=FriendlyByteBufs.create();
        try {check("create",output.isWritable() && output.refCnt()==1);} finally {output.release();}
        record Op(String name,Function<ByteBuf,ByteBuf> call,boolean retained,boolean read,boolean copy){}
        for(var op:List.of(
            new Op("readBytes",b->FriendlyByteBufs.readBytes(b,2),false,true,true),
            new Op("readSlice",b->FriendlyByteBufs.readSlice(b,2),false,true,false),
            new Op("readRetainedSlice",b->FriendlyByteBufs.readRetainedSlice(b,2),true,true,false),
            new Op("copy",FriendlyByteBufs::copy,false,false,true),
            new Op("copyIndexed",b->FriendlyByteBufs.copy(b,1,2),false,false,true),
            new Op("slice",FriendlyByteBufs::slice,false,false,false),
            new Op("sliceIndexed",b->FriendlyByteBufs.slice(b,1,2),false,false,false),
            new Op("retainedSlice",FriendlyByteBufs::retainedSlice,true,false,false),
            new Op("retainedSliceIndexed",b->FriendlyByteBufs.retainedSlice(b,1,2),true,false,false),
            new Op("duplicate",FriendlyByteBufs::duplicate,false,false,false),
            new Op("retainedDuplicate",FriendlyByteBufs::retainedDuplicate,true,false,false))){
            ByteBuf src=Unpooled.buffer().writeBytes(new byte[]{1,2,3,4});
            src.readerIndex(1);
            try {
                ByteBuf view=op.call.apply(src);
                try {
                    check(op.name+"-reader",view.readByte()==2 && src.readerIndex()==(op.read?3:1));
                    check(op.name+"-ref",src.refCnt()==(op.retained?2:1));
                    view.setByte(view.readerIndex(),66);
                    check(op.name+"-storage",src.getByte(2)==(op.copy?3:66));
                } finally { if(op.retained||op.copy)view.release(); }
            } finally {src.release();}
        }
        try {FriendlyByteBufs.copy(null);throw new AssertionError();}
        catch(NullPointerException ok){check("null-buffer",true);}
    }

    private static void reload() {
        var schedule=new ArrayList<String>();
        var pending=new CompletableFuture<Void>();
        var phase=new PreparationBarrier(){
            public <T> CompletableFuture<T> wait(T data){
                schedule.add("barrier");
                return pending.thenApply(ignored->data);
            }
        };
        var listener=new SimpleReloadListener<Integer>(){
            protected Integer prepare(SharedState s){schedule.add("prepare");return 23;}
            protected void apply(Integer n,SharedState s){schedule.add("apply"+n);}
        };
        var done=listener.reload(null,r->{schedule.add("read");r.run();},phase,r->{schedule.add("write");r.run();});
        check("reload-waits",!done.isDone() && schedule.equals(List.of("read","prepare","barrier")));
        pending.complete(null);done.join();
        check("reload-apply",schedule.equals(List.of("read","prepare","barrier","write","apply23")));
        var failed=new SimpleReloadListener<Integer>(){
            protected Integer prepare(SharedState s){throw new IllegalArgumentException();}
            protected void apply(Integer n,SharedState s){throw new AssertionError("failed preparation applied");}
        };
        try{failed.reload(null,Runnable::run,phase,Runnable::run).join();throw new AssertionError();}
        catch(CompletionException ok){check("reload-failure",ok.getCause() instanceof IllegalArgumentException);}
    }
    private static void attack(){
        var order=new ArrayList<Integer>();
        var event=AttackEntityCallback.EVENT;
        check("attack-pass",event.invoker().interact(null,null,null,null,null)==InteractionResult.PASS);
        event.register((p,w,h,t,r)->{order.add(1);return InteractionResult.PASS;});
        event.register((p,w,h,t,r)->{order.add(2);return InteractionResult.FAIL;});
        event.register((p,w,h,t,r)->{throw new AssertionError("continued after veto");});
        check("attack-first-result",event.invoker().interact(null,null,null,null,null)==InteractionResult.FAIL && order.equals(List.of(1,2)));
    }
    private static void language(boolean upstream) throws Exception {
        if(upstream){
            var launcher=Class.forName("net.fabricmc.loader.impl.launch.FabricLauncher");
            var proxy=Proxy.newProxyInstance(launcher.getClassLoader(),new Class<?>[]{launcher},
                (object,method,args)->switch(method.getName()){
                    case "getTargetClassLoader" -> launcher.getClassLoader();
                    case "isDevelopment" -> false;
                    default -> null;
                });
            Class.forName("net.fabricmc.loader.impl.launch.FabricLauncherBase")
                .getMethod("setLauncher",launcher).invoke(null,proxy);
        }
        var adapter=LanguageAdapter.getDefault();
        var factory=adapter.create(null,ConstructorTarget.class.getName()+"::<init>",IntFunction.class);
        check("constructor",((ConstructorTarget)factory.apply(11)).value==11);
        try{adapter.create(null,BadField.class.getName()+"::task",Runnable.class);throw new AssertionError();}
        catch(LanguageAdapterException expected){check("non-static-field",true);}
        var lazy=new EntrypointContainer<Object>() {
            public ModContainer getProvider(){throw new AssertionError();}
            public Object getEntrypoint(){throw new AssertionError("unexpected constructor");}
        };
        check("lazy-definition",lazy.getDefinition().isEmpty());
        ModContainer mod=(ModContainer)Proxy.newProxyInstance(ModContainer.class.getClassLoader(),new Class<?>[]{ModContainer.class},
            (proxy,m,args)->m.getName().equals("getRootPath")?Path.of("root"):InvocationHandler.invokeDefault(proxy,m,args));
        check("getRoot",mod.getRoot().equals(Path.of("root")));
    }
    public static void main(String[] args)throws Exception{
        language(args[0].equals("official"));
        buffers();
        reload();
        check("attachments-all",AttachmentSyncPredicate.all().test(null,null));
        check("attachments-only",AttachmentSyncPredicate.targetOnly().test(null,null));
        check("attachments-exclude",!AttachmentSyncPredicate.allButTarget().test(null,null));
        attack();
        System.out.println("FABRIC_PARITY "+String.join(",",results));
    }
}
