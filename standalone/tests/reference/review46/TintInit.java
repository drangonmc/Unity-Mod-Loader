package qa.unity46.tint;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.world.level.block.Blocks;
public final class TintInit implements ClientModInitializer {
    public void onInitializeClient(){
        BlockColorRegistry.register((state,world,pos,colors)->colors.add(0xffff0080),net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("minecraft:yellow_concrete")));
        BlockColorRegistry.register((state,world,pos,colors)->colors.add(0xff00ff20),net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("minecraft:purple_concrete")));
    }
}

