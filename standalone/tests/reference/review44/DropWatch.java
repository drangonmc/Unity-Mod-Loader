package qa.unity44.drop;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.registries.BuiltInRegistries;
@Mod("unity44drop")
public final class DropWatch {
    public DropWatch(){
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class,e->{
            if(e.getLevel().isClientSide() || !(e.getEntity() instanceof ItemEntity drop))return;
            var item=drop.getItem();var id=BuiltInRegistries.ITEM.getKey(item.getItem());
            if(id.getNamespace().equals("tinypipes"))System.out.println("U44 DROP "+id+" count="+item.getCount()+" at "+drop.blockPosition().toShortString());
        });
    }
}
