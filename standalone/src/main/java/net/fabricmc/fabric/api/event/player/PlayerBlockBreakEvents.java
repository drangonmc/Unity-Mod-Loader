package net.fabricmc.fabric.api.event.player;
import mc.unity.core.Actions;
import mc.unity.core.Events;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
public final class PlayerBlockBreakEvents {
    public interface Before {
        boolean beforeBlockBreak(Level world, Player player, BlockPos pos, BlockState state,
                                 BlockEntity entity);
    }
    public interface After {
        void afterBlockBreak(Level level, Player player, BlockPos pos, BlockState state, BlockEntity entity);
    }
    public interface Canceled {
        void onBlockBreakCanceled(Level level, Player player, BlockPos pos, BlockState state, BlockEntity entity);
    }
    public static final Event<After> AFTER = new mc.unity.adapter.fabric.LightEvent<After>(After.class,listeners->(world,player,pos,state,entity)->listeners.forEach(cb->cb.afterBlockBreak(world,player,pos,state,entity))) {
        protected void attach(After cb) {
            Events.BLOCK_BROKEN.listen(e -> cb.afterBlockBreak(e.level(), e.player(), e.pos(), e.state(), e.entity()));
        }
    };
    public static final Event<Canceled> CANCELED = new mc.unity.adapter.fabric.LightEvent<Canceled>(Canceled.class,listeners->(world,player,pos,state,entity)->listeners.forEach(cb->cb.onBlockBreakCanceled(world,player,pos,state,entity))) {
        protected void attach(Canceled cb) {
            Events.BLOCK_BREAK_CANCELED.listen(e -> cb.onBlockBreakCanceled(e.level(), e.player(), e.pos(), e.state(), e.entity()));
        }
    };
    public static final Event<Before> BEFORE = new mc.unity.adapter.fabric.LightEvent<Before>(Before.class,listeners->(world,player,pos,state,entity)->{for(var cb:listeners)if(!cb.beforeBlockBreak(world,player,pos,state,entity))return false;return true;}) {
        protected void attach(Before cb) {
            Actions.attach(new Actions.Adapter() {
                public boolean handles(Actions.Kind kind) { return kind == Actions.Kind.BREAK; }
                public void accept(Actions.Action a) {
                    if (a.cancelled) return;
                    var entity = a.level.getBlockEntity(a.pos);
                    if (!cb.beforeBlockBreak(a.level, a.player, a.pos, a.state, entity)) {
                        a.cancelled = true;
                        if (Events.BLOCK_BREAK_CANCELED.listening())
                            Events.BLOCK_BREAK_CANCELED.post(new Events.BrokenBlock(a.level, a.player, a.pos, a.state, entity));
                    }
                }
            });
        }
    };
}
