package mc.unity.runtime;

import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class SignPowerHooks {
    private SignPowerHooks() {}

    public static boolean sign(SignBlockEntity sign, UnaryOperator<SignText> proposal, boolean front, Player editor) {
        var host=ServerHooks.pluginHost();
        if(host==null || !(editor instanceof ServerPlayer player) || !(sign.getLevel() instanceof ServerLevel world))
            return sign.updateText(proposal,front);
        var previous=sign.getText(front);
        var next=host.editSign(player,sign,front,proposal.apply(previous));
        // Preserve a listener's replacement block or concurrent edit. Vanilla still clears the editor and resends.
        if(next==null || sign.isRemoved() || previous!=sign.getText(front) || world.getBlockEntity(sign.getBlockPos())!=sign)
            return false;
        return sign.setText(next,front);
    }

    public static int power(int proposed,Level level,BlockPos pos,int old) {
        if(proposed==old || !(level instanceof ServerLevel world))return proposed;
        var host=ServerHooks.pluginHost();
        return host==null ? proposed : Math.clamp(host.redstone(world,pos,old,proposed),0,15);
    }

    public static int wire(int proposed,Level level,BlockPos pos,BlockState state) {
        return power(proposed,level,pos,state.getValue(BlockStateProperties.POWER));
    }

    public static boolean buttonChange(boolean proposed,boolean old,Level level,BlockPos pos) {
        if(proposed==old)return false;
        return (power(proposed?15:0,level,pos,old?15:0)>0)!=old;
    }

    public static boolean activate(BlockState state,Level level,BlockPos pos,boolean button) {
        boolean old=state.getValue(BlockStateProperties.POWERED);
        return buttonChange(button || !old,old,level,pos);
    }
}
