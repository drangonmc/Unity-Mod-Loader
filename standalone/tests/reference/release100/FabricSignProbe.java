package qa.release100;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import mc.unity.runtime.ServerHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.bukkit.block.sign.Side;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Drive the same NMS calls used after sign packet validation and lever interaction. */
public final class FabricSignProbe extends JavaPlugin implements Listener {
    private static final BlockPos SIGN=new BlockPos(2,201,2), LEVER=new BlockPos(5,201,2), WIRE=new BlockPos(9,201,2);
    private int signEvents, leverEvents, wireEvents;
    private boolean veto;
    public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler
    public void change(SignChangeEvent event) {
        if(event.getBlock().getX()!=SIGN.getX())return;
        signEvents++;
        if(event.getSide()==Side.BACK)event.setCancelled(true);
        else {
            event.setLine(0,"approved");
            event.line(2,net.kyori.adventure.text.Component.text("formatted"));
        }
    }
    @EventHandler
    public void power(BlockRedstoneEvent event){
        var b=event.getBlock();
        if(b.getY()!=201 || b.getZ()!=2)return;
        if(b.getX()==LEVER.getX()){
            leverEvents++;
            if(veto)event.setNewCurrent(event.getOldCurrent());
        }
        if(b.getX()==WIRE.getX()){
            wireEvents++;
            if(event.getNewCurrent()>0)event.setNewCurrent(7);
        }
    }
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try {
            var game=ServerHooks.currentServer();var world=game.overworld();
            var profile=new GameProfile(UUID.nameUUIDFromBytes("SignCheck".getBytes(java.nio.charset.StandardCharsets.US_ASCII)),"SignCheck");
            var player=new ServerPlayer(game,world,profile,ClientInformation.createDefault());
            var sign=(SignBlockEntity)world.getBlockEntity(SIGN);
            var lines=List.of(FilteredText.passThrough("submitted"),FilteredText.passThrough("original"),FilteredText.EMPTY,FilteredText.EMPTY);
            sign.updateSignText(player,true,lines);
            require(signEvents==0,"unauthorized sign edit dispatched");
            sign.setAllowedPlayerEditor(player.getUUID());
            sign.updateSignText(player,true,lines);
            require(signEvents==1 && sign.getPlayerWhoMayEdit()==null,"front dispatch/editor");
            require("approved".equals(sign.getText(true).getMessage(0,false).getString()),"legacy line");
            require("original".equals(sign.getText(true).getMessage(1,false).getString()),"unchanged line");
            require("formatted".equals(sign.getText(true).getMessage(2,false).getString()),"component line");
            var back=sign.getText(false);
            sign.setAllowedPlayerEditor(player.getUUID());
            sign.updateSignText(player,false,lines);
            require(signEvents==2 && sign.getText(false)==back && sign.getPlayerWhoMayEdit()==null,"back cancellation");
            var lever=(LeverBlock)world.getBlockState(LEVER).getBlock();
            veto=true;
            lever.pull(world.getBlockState(LEVER),world,LEVER,player);
            require(leverEvents==1 && !world.getBlockState(LEVER).getValue(BlockStateProperties.POWERED),"lever veto");
            veto=false;
            lever.pull(world.getBlockState(LEVER),world,LEVER,player);
            require(leverEvents==2 && world.getBlockState(LEVER).getValue(BlockStateProperties.POWERED),"lever on");
            world.setBlockAndUpdate(WIRE.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            require(wireEvents>0 && world.getBlockState(WIRE).getValue(BlockStateProperties.POWER)==7,"wire override");
            world.setBlockAndUpdate(WIRE.east(),Blocks.AIR.defaultBlockState());
            require(world.getBlockState(WIRE).getValue(BlockStateProperties.POWER)==0,"wire off");
            getLogger().info("SIGN_POWER_OK sign="+signEvents+" lever="+leverEvents+" wire="+wireEvents);
        }catch(Throwable problem){
            getLogger().log(java.util.logging.Level.SEVERE,"SIGN_POWER_FAILURE",problem);
        }
        return true;
    }
}
