package net.minecraftforge.fml;
import java.util.Objects;
import net.minecraftforge.eventbus.api.bus.BusGroup;

public abstract class ModContainer {
    private final BusGroup group;
    protected ModContainer(BusGroup group){this.group=Objects.requireNonNull(group);}
    public final String getModId(){return group.name();}
    public BusGroup getModBusGroup(){return group;}
}
