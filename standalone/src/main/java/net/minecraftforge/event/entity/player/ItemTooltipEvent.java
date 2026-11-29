package net.minecraftforge.event.entity.player;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import mc.unity.adapter.forge.CommandBus;
public final class ItemTooltipEvent extends MutableEvent implements PlayerEvent {
    public static final EventBus<ItemTooltipEvent> BUS=new CommandBus<>();
    private final ItemStack stack;private final Player player;private final List<Component> lines;private final TooltipFlag flags;private final Item.TooltipContext context;private final TooltipDisplay display;
    public ItemTooltipEvent(ItemStack stack,Player player,List<Component> lines,TooltipFlag flags,Item.TooltipContext context,TooltipDisplay display){
        this.stack=stack;this.player=player;this.lines=lines;this.flags=flags;this.context=context;this.display=display;
    }
    public Player getEntity(){return player;}public ItemStack getItemStack(){return stack;}
    public Item.TooltipContext getContext(){return context;}public TooltipDisplay getDisplay(){return display;}
    public TooltipFlag getFlags(){return flags;}public List<Component> getToolTip(){return lines;}
}
