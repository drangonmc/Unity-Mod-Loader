package qa.review62;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("transactionprobe")
public final class TransactionProbe {
    static final Identifier ID = Identifier.parse("transactionprobe:probe");
    static final BlockPos AT = new BlockPos(11,210,11);
    private boolean pending;
    public static final class Probe extends Item {
        public Probe() { super(new Properties().setId(ResourceKey.create(Registries.ITEM,ID))); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p = ctx.getPlayer();
            ctx.getLevel().setBlockAndUpdate(AT,Blocks.BRICKS.defaultBlockState());
            p.getInventory().setItem(7,new ItemStack(Items.STICK));
            p.containerMenu.setCarried(new ItemStack(Items.BRICK));
            ctx.getLevel().addFreshEntity(new ItemEntity(ctx.getLevel(),11.5,210.5,11.5,new ItemStack(Items.STONE)));
            ctx.getItemInHand().shrink(1);
            return InteractionResult.SUCCESS;
        }
    }
    public TransactionProbe(IEventBus bus) {
        var items=DeferredRegister.create(Registries.ITEM,"transactionprobe");
        items.register("probe",Probe::new); items.register(bus);
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,e->{e.getServer().overworld().setChunkForced(0,0,true);pending=true;});
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class,e->{
            var server=e.getServer();var level=server.overworld();
            if(!pending || !level.isPositionEntityTicking(AT))return;
            pending=false;
            var p=new ServerPlayer(server,level,new GameProfile(new UUID(0,713),"PlacementWitness"),ClientInformation.createDefault());
            var rich=new java.util.HashSet<String>();
            p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> packet, io.netty.channel.ChannelFutureListener completion) {
                    if(packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket text) {
                        text.content().visit((style,part)->{
                            if (style.getColor()!=null && part.startsWith("review-"))
                                rich.add(part+"="+style.getColor().getValue());
                            return java.util.Optional.empty();
                        },net.minecraft.network.chat.Style.EMPTY);
                    }
                }
            };
            p.getAbilities().mayBuild=true;
            var probe=BuiltInRegistries.ITEM.getValue(ID);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(probe,3));
            p.getInventory().setItem(7,new ItemStack(Items.APPLE,4));
            var hit=new BlockHitResult(Vec3.atCenterOf(AT.below()),Direction.UP,AT.below(),false);
            var ctx=new UseOnContext(p,InteractionHand.MAIN_HAND,hit);
            var result=p.getMainHandItem().useOn(ctx);
            if(result!=InteractionResult.FAIL || !level.getBlockState(AT).isAir() || p.getMainHandItem().getCount()!=3 ||
                !p.getInventory().getItem(7).is(Items.APPLE) || p.getInventory().getItem(7).getCount()!=4 ||
                !p.containerMenu.getCarried().isEmpty() || !level.getEntitiesOfClass(ItemEntity.class,new AABB(AT)).isEmpty())
                throw new AssertionError("Incomplete rollback: "+result+" "+p.getInventory().getItem(7)+" "+p.containerMenu.getCarried());
            if(!rich.equals(java.util.Set.of("review-markup=16733525","review-component=5592575")))
                throw new AssertionError("Rich text colors "+rich);
            var horse=net.minecraft.world.entity.EntityTypes.HORSE.create(level,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            p.openHorseInventory(horse,new SimpleContainer(2));
            var cow=net.minecraft.world.entity.EntityTypes.COW.create(level,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            cow.addTag("review-death");cow.setPos(11,210,11);level.addFreshEntity(cow);
            var direct=new net.minecraft.world.damagesource.DamageSource(Holder.direct(new net.minecraft.world.damagesource.DamageType("review",0F)));
            cow.hurtServer(level,direct,1F);cow.kill(level);cow.die(level.damageSources().generic());
            System.out.println("TRANSACTION62 block=air hand=3 otherSlot=4 cursor=empty entities=0");
        });
    }
}
