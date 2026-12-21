package qa.review62;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.builtin.*;

@Mod("dataprobe")
public final class DataProbe {
    public DataProbe(ModContainer container) {
        var builder = new ModConfigSpec.Builder();
        var value = builder.define("flag", true);
        container.registerConfig(ModConfig.Type.COMMON, builder.build());
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> e.getDispatcher().register(
            Commands.literal("reviewdatamap").executes(context -> {
                try {
                    var entry = (Compostable)Holder.class.getMethod("getData", DataMapType.class)
                        .invoke(new net.minecraft.world.item.ItemStack(Items.DIAMOND).typeHolder(), NeoForgeDataMaps.COMPOSTABLES);
                    var server=context.getSource().getServer();
                    var rock=net.minecraft.world.level.block.Blocks.STONE;
                    var waxed=net.minecraft.world.item.HoneycombItem.getWaxed(rock.defaultBlockState()).orElseThrow();
                    var next=net.minecraft.world.level.block.WeatheringCopper.getNext(rock).orElseThrow();
                    var previous=net.minecraft.world.level.block.WeatheringCopper.getPrevious(next).orElseThrow();
                    var level=server.overworld();var at=new net.minecraft.core.BlockPos(7,158,7);
                    level.setBlockAndUpdate(at,rock.defaultBlockState());
                    var actor=new net.minecraft.server.level.ServerPlayer(server,level,new com.mojang.authlib.GameProfile(new java.util.UUID(0,631),"StripWitness"),net.minecraft.server.level.ClientInformation.createDefault());
                    actor.getAbilities().mayBuild=true;
                    actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(Items.IRON_AXE));
                    var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at),net.minecraft.core.Direction.UP,at,false);
                    var use=new net.minecraft.world.item.context.UseOnContext(actor,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
                    actor.getMainHandItem().useOn(use);
                    if(!level.getBlockState(at).is(net.minecraft.world.level.block.Blocks.BRICKS))throw new AssertionError("Strippable did not change the block");
                    var fuel=net.neoforged.neoforge.common.extensions.IItemStackExtension.class.getMethod("getBurnTime",net.minecraft.world.item.crafting.RecipeType.class,net.minecraft.world.level.block.entity.FuelValues.class);
                    int duration=(Integer)fuel.invoke(new net.minecraft.world.item.ItemStack(Items.APPLE),net.minecraft.world.item.crafting.RecipeType.SMELTING,server.fuelValues());
                    if(!waxed.is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK) || next!=net.minecraft.world.level.block.Blocks.IRON_BLOCK ||
                        previous!=rock || duration!=437)throw new AssertionError("Material data maps "+waxed+" "+next+" "+previous+" "+duration);
                    System.out.println("REVIEW_TRANSITIONS wax=gold oxide=iron fuel=437");
                    System.out.println("REVIEW_MAP chance=" + (entry == null ? "absent" : entry.chance()) + " flag=" + value.get());
                } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
                return 1;
            })));
    }
}
