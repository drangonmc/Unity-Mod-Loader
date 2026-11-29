package net.minecraftforge.fluids;
import net.minecraft.world.entity.Entity;
public class FluidType {
    private final boolean swimmable;
    public FluidType(Properties properties){swimmable=properties.swimmable;}
    public boolean canSwim(Entity entity){return swimmable;}
    public static final class Properties {
        private boolean swimmable=true;
        public static Properties create(){return new Properties();}
        public Properties canSwim(boolean value){swimmable=value;return this;}
    }
}
