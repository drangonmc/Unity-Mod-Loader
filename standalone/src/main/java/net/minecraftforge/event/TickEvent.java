package net.minecraftforge.event;
import net.minecraftforge.fml.LogicalSide;
import net.minecraft.world.level.Level;
import java.util.function.BooleanSupplier;
import mc.unity.adapter.forge.CommandBus;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;
public interface TickEvent {
    interface RenderTickEvent extends TickEvent {
        record Pre(net.minecraft.client.DeltaTracker timer) implements RecordEvent,RenderTickEvent { public static final EventBus<Pre> BUS=new CommandBus<>(); }
        record Post(net.minecraft.client.DeltaTracker timer) implements RecordEvent,RenderTickEvent { public static final EventBus<Post> BUS=new CommandBus<>(); }
    }
    interface ServerTickEvent extends TickEvent {
        BooleanSupplier haveTimeSupplier();
        MinecraftServer server();
        default boolean haveTime() {
            return haveTimeSupplier().getAsBoolean();
        }
        record Pre(BooleanSupplier haveTimeSupplier, MinecraftServer server)
            implements RecordEvent, ServerTickEvent {
            public static final EventBus<Pre> BUS = new CommandBus<>();
        }
        record Post(BooleanSupplier haveTimeSupplier, MinecraftServer server)
            implements RecordEvent, ServerTickEvent {
            public static final EventBus<Post> BUS = new CommandBus<>();
        }
    }
    interface PlayerTickEvent extends TickEvent {
        net.minecraftforge.fml.LogicalSide side();
        record Pre(net.minecraft.world.entity.player.Player player, net.minecraftforge.fml.LogicalSide side) implements RecordEvent, PlayerTickEvent {
            public static final EventBus<Pre> BUS = new CommandBus<>();
            public Pre(net.minecraft.world.entity.player.Player player) {
                this(player, player.level().isClientSide() ? net.minecraftforge.fml.LogicalSide.CLIENT : net.minecraftforge.fml.LogicalSide.SERVER);
            }
            public static void fire(net.minecraft.world.entity.player.Player player) {
                var bus = (CommandBus<Pre>)BUS;
                if (!bus.empty()) bus.dispatch(new Pre(player));
            }
        }
        record Post(net.minecraft.world.entity.player.Player player, net.minecraftforge.fml.LogicalSide side) implements RecordEvent, PlayerTickEvent {
            public static final EventBus<Post> BUS = new CommandBus<>();
            public Post(net.minecraft.world.entity.player.Player player) {
                this(player, player.level().isClientSide() ? net.minecraftforge.fml.LogicalSide.CLIENT : net.minecraftforge.fml.LogicalSide.SERVER);
            }
            public static void fire(net.minecraft.world.entity.player.Player player) {
                var bus = (CommandBus<Post>)BUS;
                if (!bus.empty()) bus.dispatch(new Post(player));
            }
        }
    }
    interface ClientTickEvent extends TickEvent {
        record Pre() implements RecordEvent, ClientTickEvent {
            public static final EventBus<Pre> BUS = new CommandBus<>();
            public static final Pre INSTANCE = new Pre();
        }
        record Post() implements RecordEvent, ClientTickEvent {
            public static final EventBus<Post> BUS = new CommandBus<>();
            public static final Post INSTANCE = new Post();
        }
    }
interface LevelTickEvent extends TickEvent {
        LogicalSide side();

        Level level();

        BooleanSupplier haveTimeSupplier();

        
        default boolean haveTime() {
            return haveTimeSupplier().getAsBoolean();
        }

        record Pre(LogicalSide side, Level level, BooleanSupplier haveTimeSupplier) implements RecordEvent, LevelTickEvent {
            public static final EventBus<Pre> BUS = EventBus.create(Pre.class);
        }

        record Post(LogicalSide side, Level level, BooleanSupplier haveTimeSupplier) implements RecordEvent, LevelTickEvent {
            public static final EventBus<Post> BUS = EventBus.create(Post.class);
        }
    }
}
