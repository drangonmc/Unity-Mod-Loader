package qa.unity52;
import snownee.jade.api.*;
@WailaPlugin
public class JadePlugin implements IWailaPlugin {
    public void register(IWailaCommonRegistration reg){System.out.println("U52 JADE common extension discovered");}
    public void registerClient(IWailaClientRegistration reg){
        System.out.println("U52 JADE client extension discovered");
        reg.registerBlockComponent(new IComponentProvider<BlockAccessor>(){
            boolean seen;
            public net.minecraft.resources.Identifier getUid(){return net.minecraft.resources.Identifier.parse("unity52:observed");}
            public void appendTooltip(ITooltip tooltip,BlockAccessor target,snownee.jade.api.config.IPluginConfig config){
                if(!seen){seen=true;System.out.println("U52 JADE displayed "+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(target.getBlock()));}
            }
        },net.minecraft.world.level.block.Block.class);
    }
}
