package mc.unity.adapter.neoforge;
import java.util.*;
import java.util.function.Predicate;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;
public final class Multipart {
    public interface Parent {
        default boolean isMultipartEntity(){return false;}
        default PartEntity<?>[] getParts(){return null;}
    }
    public interface Index {Object unityPartIndex();}
    @SuppressWarnings("unchecked")
    public static void track(Entity entity,boolean add){
        if(entity instanceof EnderDragon || !((Parent)entity).isMultipartEntity())return;
        var parts=Objects.requireNonNull(((Parent)entity).getParts(),"Multipart entity with no parts");
        Object index=((Index)entity.level()).unityPartIndex();
        for(var part:parts){
            if(part.getParent()!=entity)throw new IllegalArgumentException("Mismatched multipart parent");
            if(index instanceof Int2ObjectMap<?> table){
                var map=(Int2ObjectMap<PartEntity<?>>)table;
                if(add)map.put(part.getId(),part);else map.remove(part.getId(),part);
            }else{
                var list=(List<PartEntity<?>>)index;
                if(add)list.add(part);else list.remove(part);
            }
        }
    }
    private static Collection<?> parts(Level level){return level.dragonParts();}
    public static <T extends Entity> void append(Level level,EntityTypeTest<Entity,T> type,AABB box,Predicate<? super T> selector,List<? super T> out,int max){
        if(out.size()>=max)return;
        for(Object entry:parts(level)){
            var p=(PartEntity<?>)entry;T value=type.tryCast(p);
            if(value!=null && box.intersects(value.getBoundingBox()) && selector.test(value) && !out.contains(value)){
                out.add(value);if(out.size()>=max)return;
            }
        }
    }
    public static <T extends Entity> boolean any(boolean vanilla,Level level,EntityTypeTest<Entity,T> type,AABB box,Predicate<? super T> selector){
        if(vanilla)return true;
        for(Object entry:parts(level)){T v=type.tryCast((PartEntity<?>)entry);if(v!=null && box.intersects(v.getBoundingBox()) && selector.test(v))return true;}
        return false;
    }
}

