package net.minecraftforge.client.event;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;

public record AddGuiOverlayLayersEvent(ForgeLayeredDraw getLayeredDraw) implements RecordEvent {
    public static final EventBus<AddGuiOverlayLayersEvent> BUS = new CommandBus<>();
}
