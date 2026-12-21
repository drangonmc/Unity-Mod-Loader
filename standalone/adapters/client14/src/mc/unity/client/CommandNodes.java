/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 * Modified by Unity for the Minecraft 26.2 client adapter.
 */
package mc.unity.client;
import java.util.*;
import com.mojang.brigadier.tree.CommandNode;

public final class CommandNodes {
    public static <S> void copy(CommandNode<S> source,CommandNode<S> dest) {
        var nodes=Collections.newSetFromMap(new IdentityHashMap<CommandNode<S>,Boolean>());
        var pending=new ArrayDeque<CommandNode<S>>();pending.add(source);
        while(!pending.isEmpty()){
            var node=pending.removeFirst();if(!nodes.add(node))continue;
            pending.addAll(node.getChildren());if(node.getRedirect()!=null)pending.add(node.getRedirect());
        }
        var copies=new IdentityHashMap<CommandNode<S>,CommandNode<S>>();copies.put(source,dest);
        var building=Collections.newSetFromMap(new IdentityHashMap<CommandNode<S>,Boolean>());
        for(var node:nodes)allocate(node,copies,building);
        for(var node:nodes)for(var child:node.getChildren())copies.get(node).addChild(copies.get(child));
    }
    private static <S> CommandNode<S> allocate(CommandNode<S> node,Map<CommandNode<S>,CommandNode<S>> copies,Set<CommandNode<S>> building){
        var existing=copies.get(node);if(existing!=null)return existing;
        if(!building.add(node))throw new IllegalArgumentException("Circular Brigadier redirect chain at "+node.getName());
        var builder=node.createBuilder();var target=node.getRedirect();
        if(target!=null)builder.forward(allocate(target,copies,building),node.getRedirectModifier(),node.isFork());
        var result=builder.build();building.remove(node);copies.put(node,result);return result;
    }
}
