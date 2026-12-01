package net.neoforged.neoforge.client.extensions.common;
import java.util.*;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public final class RegisterClientExtensionsEvent extends Event implements IModBusEvent {
    private static final Map<Block,IClientBlockExtensions> blocks=new IdentityHashMap<>();
    public void registerBlock(IClientBlockExtensions extensions,Block... targets){
        for(var block:targets) if(blocks.putIfAbsent(block,Objects.requireNonNull(extensions))!=null)
            throw new IllegalArgumentException("Duplicate block client extension "+block);
    }
    static IClientBlockExtensions of(Block block){return blocks.getOrDefault(block,IClientBlockExtensions.DEFAULT);}
    public static void clear(){blocks.clear();}
}
