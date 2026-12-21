package mc.unity.plugins;

import com.mojang.brigadier.builder.*;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.*;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.*;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** A per-player, outgoing tree. The server dispatcher is never modified by packet listeners. */
final class ClientCommandTree implements ClientboundCommandsPacket.NodeInspector<CommandSourceStack> {
    final RootCommandNode<CommandSourceStack> root=new RootCommandNode<>();
    private final Map<CommandNode<net.minecraft.commands.CommandSourceStack>,CommandNode<CommandSourceStack>> views=new IdentityHashMap<>();
    private final Map<CommandNode<CommandSourceStack>,CommandNode<net.minecraft.commands.CommandSourceStack>> originals=new IdentityHashMap<>();
    private final ClientboundCommandsPacket.NodeInspector<net.minecraft.commands.CommandSourceStack> vanilla;
    private final net.minecraft.commands.CommandSourceStack nativeSource;
    private final CommandSourceStack noPermissions;
    ClientCommandTree(Host host,ServerPlayer p,RootCommandNode<net.minecraft.commands.CommandSourceStack> source,
                      ClientboundCommandsPacket.NodeInspector<net.minecraft.commands.CommandSourceStack> inspector){
        vanilla=inspector;nativeSource=p.createCommandSourceStack();
        noPermissions=host.paperSource(net.minecraft.commands.Commands.createCompilationContext(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS));
        views.put(source,root);originals.put(root,source);
        Set<CommandNode<net.minecraft.commands.CommandSourceStack>> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        var queue=new ArrayDeque<CommandNode<net.minecraft.commands.CommandSourceStack>>();queue.add(source);
        while(!queue.isEmpty()){
            var node=queue.remove();if(!seen.add(node))continue;
            var view=node(node);
            if(node.getRedirect()!=null)queue.add(node.getRedirect());
            for(var child:node.getChildren()){view.addChild(node(child));queue.add(child);}
        }
    }
    private CommandNode<CommandSourceStack> node(CommandNode<net.minecraft.commands.CommandSourceStack> node){
        var known=views.get(node);if(known!=null)return known;
        ArgumentBuilder<CommandSourceStack,?> builder;
        if(node instanceof LiteralCommandNode<?> literal)builder=LiteralArgumentBuilder.literal(literal.getLiteral());
        else if(node instanceof ArgumentCommandNode<net.minecraft.commands.CommandSourceStack,?> arg) {
            var b=RequiredArgumentBuilder.<CommandSourceStack,Object>argument(arg.getName(),castType(arg.getType()));
            if(arg.getCustomSuggestions()!=null)b.suggests((ctx,suggestions)->arg.getCustomSuggestions().getSuggestions(nativeContext(ctx),suggestions));
            builder=b;
        }else throw new IllegalArgumentException("Unknown command node "+node.getClass().getName());
        builder.requires(s->node.canUse(nativeSource));
        if(node.getCommand()!=null)builder.executes(ctx->node.getCommand().run(nativeContext(ctx)));
        CommandNode<CommandSourceStack> result=builder.build();
        // Resolve redirects from the identity map after the traversal has allocated every node.
        // This also preserves a redirect to self and arbitrary redirect cycles without recursion.
        var target=node.getRedirect();
        if(target!=null) {
            if(result instanceof LiteralCommandNode<CommandSourceStack> literal) {
                result=new LiteralCommandNode<>(literal.getLiteral(),literal.getCommand(),literal.getRequirement(),null,null,node.isFork()){
                    @Override public CommandNode<CommandSourceStack> getRedirect(){return views.get(target);}
                };
            }else{
                @SuppressWarnings("unchecked")
                var arg=(ArgumentCommandNode<CommandSourceStack,Object>)result;
                result=new ArgumentCommandNode<>(arg.getName(),arg.getType(),arg.getCommand(),arg.getRequirement(),null,null,node.isFork(),arg.getCustomSuggestions()){
                    @Override public CommandNode<CommandSourceStack> getRedirect(){return views.get(target);}
                };
            }
        }
        views.put(node,result);originals.put(result,node);return result;
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static com.mojang.brigadier.arguments.ArgumentType<Object> castType(com.mojang.brigadier.arguments.ArgumentType<?> type){
        return (com.mojang.brigadier.arguments.ArgumentType)type;
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private CommandContext<net.minecraft.commands.CommandSourceStack> nativeContext(CommandContext<CommandSourceStack> context){
        return ((CommandContext)context).copyFor(nativeSource);
    }
    public Identifier suggestionId(ArgumentCommandNode<CommandSourceStack,?> node){
        if(originals.get(node) instanceof ArgumentCommandNode<net.minecraft.commands.CommandSourceStack,?> original)return vanilla.suggestionId(original);
        return node.getCustomSuggestions()==null?null:Identifier.withDefaultNamespace("ask_server");
    }
    public boolean isExecutable(CommandNode<CommandSourceStack> node){return node.getCommand()!=null;}
    public boolean isRestricted(CommandNode<CommandSourceStack> node){
        var original=originals.get(node);
        return original!=null?vanilla.isRestricted(original):!node.canUse(noPermissions);
    }
}
