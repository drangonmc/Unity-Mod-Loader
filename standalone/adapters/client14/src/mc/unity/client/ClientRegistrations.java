package mc.unity.client;
import java.util.*;
import java.util.function.Function;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.object.skull.SkullModelBase;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.SkullBlock;
import net.neoforged.neoforge.client.event.*;
import mc.unity.runtime.Platforms;

public final class ClientRegistrations {
    private static Map<SkullBlock.Type,Identifier> skins;
    private static Map<SkullBlock.Type,Identifier> base;
    private static Map<SkullBlock.Type,Function<EntityModelSet,SkullModelBase>> models=Map.of();
    private static Map<EntityType<?>,Identifier> shaders=Map.of();
    public static Map<SkullBlock.Type,Identifier> skins(Map<SkullBlock.Type,Identifier> original){
        base=Map.copyOf(original);skins=new HashMap<>(base);return skins;
    }
    public static void init(){
        try{Class.forName(SkullBlockRenderer.class.getName(),true,SkullBlockRenderer.class.getClassLoader());}
        catch(ClassNotFoundException e){throw new AssertionError(e);}
        var skulls=new HashMap<SkullBlock.Type,Function<EntityModelSet,SkullModelBase>>();
        Platforms.clientModEvent(new EntityRenderersEvent.CreateSkullModels(skulls,skins));models=Map.copyOf(skulls);
        var registered=new HashMap<EntityType<?>,Identifier>();Platforms.clientModEvent(new RegisterEntitySpectatorShadersEvent(registered));shaders=Map.copyOf(registered);
    }
    public static SkullModelBase skull(EntityModelSet set,SkullBlock.Type type){
        var factory=models.get(type);return factory==null?null:factory.apply(set);
    }
    public static Identifier shader(Entity entity){return entity==null?null:shaders.get(entity.getType());}
    public static void clear(){models=Map.of();shaders=Map.of();if(skins!=null){skins.clear();skins.putAll(base);}}
}
