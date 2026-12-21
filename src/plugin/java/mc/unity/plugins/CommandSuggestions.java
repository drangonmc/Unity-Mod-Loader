package mc.unity.plugins;

import com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent;
import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.RootCommandNode;
import java.util.concurrent.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

final class CommandSuggestions implements AutoCloseable {
    private final Host host;
    private final ExecutorService executor=Executors.newFixedThreadPool(2,Thread.ofPlatform().daemon().name("Unity command events-",0).factory());
    private final ConcurrentMap<Object, Job> suggestions=new ConcurrentHashMap<>(), trees=new ConcurrentHashMap<>();
    private volatile boolean closed;
    CommandSuggestions(Host host){this.host=host;}
    private record Job(Runnable latest) {}
    private void submit(ConcurrentMap<Object,Job> jobs,Object key,Runnable run) {
        if(closed)return;
        Job scheduled=new Job(run);
        if(jobs.put(key,scheduled)!=null)return;
        try {
            executor.execute(()->{
                while(!closed){
                    var current=jobs.get(key);
                    if(current==null)return;
                    try{current.latest.run();}
                    catch(Throwable err){if(err instanceof VirtualMachineError fatal)throw fatal;if(err instanceof ThreadDeath death)throw death;Host.LOG.log(java.util.logging.Level.WARNING,"Command event",err);}
                    if(jobs.remove(key,current))return;
                }
            });
        } catch(RejectedExecutionException stopped){jobs.remove(key);}
    }
    private boolean live(ServerPlayer player,ServerGamePacketListenerImpl connection){
        return !closed && connection!=null && connection.isAcceptingMessages() && connection.getPlayer()==player;
    }
    boolean suggest(ServerPlayer p,ServerboundCommandSuggestionPacket request,Runnable fallback) {
        if(closed || AsyncTabCompleteEvent.getHandlerList().getRegisteredListeners().length==0)return false;
        var connection=p.connection;if(connection==null)return false;
        var sender=host.views.player(p);
        String input=request.getCommand();
        submit(suggestions,connection,()->{
            if(!live(p,connection))return;
            var event=new AsyncTabCompleteEvent(sender,input,true,null);
            host.fire(event);
            if(event.isCancelled())return;
            if(!event.isHandled()){
                host.game.execute(()->{if(live(p,connection))fallback.run();});
                return;
            }
            var result=new SuggestionsBuilder(input,Math.max(input.startsWith("/")?1:0,input.lastIndexOf(' ')+1));
            for(var choice:event.completions()){
                var tooltip=choice.tooltip()==null?null:host.nativeReason(choice.tooltip());
                result.suggest(choice.suggestion(),tooltip);
            }
            if(live(p,connection))connection.send(new ClientboundCommandSuggestionsPacket(request.getId(),result.build()));
        });
        return true;
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    boolean tree(ServerPlayer p,RootCommandNode<CommandSourceStack> root,ClientboundCommandsPacket.NodeInspector<CommandSourceStack> inspector){
        if(closed || AsyncPlayerSendCommandsEvent.getHandlerList().getRegisteredListeners().length==0)return false;
        var connection=p.connection;if(connection==null)return false;var player=host.views.player(p);
        var tree=new ClientCommandTree(host,p,root,inspector);
        submit(trees,connection,()->{
            if(!live(p,connection))return;
            host.fire(new AsyncPlayerSendCommandsEvent<>(player,tree.root,false));
            host.game.execute(()->{
                if(!live(p,connection))return;
                host.fire(new AsyncPlayerSendCommandsEvent<>(player,tree.root,true));
                connection.send(new ClientboundCommandsPacket(tree.root,tree));
            });
        });
        return true;
    }
    public void close(){
        closed=true;suggestions.clear();trees.clear();executor.shutdownNow();
        try{if(!executor.awaitTermination(10,TimeUnit.SECONDS))Host.LOG.warning("Command event workers still active");}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
}
