package qa.surfacefabric;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;

/** Vanilla-only experience behavior in a genuine Fabric entrypoint. */
public final class FabricOre implements ModInitializer {
    public static int invoked,flagTrue;
    private static class Ore extends Block {
        final boolean direct;
        Ore(boolean direct,Properties p){super(p);this.direct=direct;}
        @Override public void spawnAfterBreak(BlockState state,ServerLevel world,BlockPos pos,ItemStack stack,boolean drop){
            invoked++;if(drop)flagTrue++;
            if(direct || drop)popExperience(world,pos,5);
        }
    }
    public static class Token extends net.minecraft.world.item.Item {
        Token(Properties properties){super(properties);}
        public net.minecraft.world.item.ItemStackTemplate getCraftingRemainder(ItemStack stack){
            return new net.minecraft.world.item.ItemStackTemplate(stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                ?net.minecraft.world.item.Items.DIAMOND:net.minecraft.world.item.Items.IRON_INGOT);
        }
    }
    public void onInitialize(){
        var token=ResourceKey.create(Registries.ITEM,Identifier.parse("surfacefabric:token"));
        Registry.register(BuiltInRegistries.ITEM,token,new Token(new net.minecraft.world.item.Item.Properties().setId(token)));
        for(boolean direct:new boolean[]{false,true}){
            var id=ResourceKey.create(Registries.BLOCK,Identifier.parse("surfacefabric:"+(direct?"direct":"conditional")));
            Registry.register(BuiltInRegistries.BLOCK,id,new Ore(direct,BlockBehaviour.Properties.of().strength(1).setId(id)));
        }
    }
}
