package mc.unity.adapter.neoforge;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
public final class StorageGameplay {
    public static java.util.List<net.minecraft.network.chat.Component> tooltip(java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.ItemStack stack,net.minecraft.world.item.Item.TooltipContext context,Player player,net.minecraft.world.item.TooltipFlag flag) {
        var type=net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class;
        if(NeoBus.clientEvent(type))NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.ItemTooltipEvent(stack,player,lines,flag,context,
            stack.getOrDefault(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY,net.minecraft.world.item.component.TooltipDisplay.DEFAULT)));
        return lines;
    }
    public static void pre(Player player){
        if(NeoBus.clientEvent(PlayerTickEvent.Pre.class)||NeoBus.clientEvent(PlayerTickEvent.class))NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(player));
    }
    public static void post(Player player){
        if(NeoBus.clientEvent(PlayerTickEvent.Post.class)||NeoBus.clientEvent(PlayerTickEvent.class))NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
    }
}
