package net.minecraftforge.client.gui.overlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

@FunctionalInterface
public interface ForgeLayer {
    void extract(GuiGraphicsExtractor graphics, DeltaTracker delta);
}
