package net.minecraftforge.fml.util.thread;
import net.minecraftforge.fml.LogicalSide;
public class EffectiveSide {
    public static LogicalSide get(){
        var current=mc.unity.runtime.ServerHooks.currentServer();
        if(current!=null && current.isSameThread())return LogicalSide.SERVER;
        return net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()?LogicalSide.CLIENT:LogicalSide.SERVER;
    }
}
