package mc.unity.adapter.neoforge;
import java.util.*;
import java.util.function.Predicate;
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
    public interface Index {Map<Integer,PartEntity<?>> unityPartIndex();}
    public static void track(Entity entity,boolean add){
        if(entity instanceof EnderDragon || !(entity.level() instanceof Index owner) || !((Parent)entity).isMultipartEntity())return;
        var parts=Objects.requireNonNull(((Parent)entity).getParts(),"Multipart entity with no parts");
        var index=owner.unityPartIndex();
        for(var part:parts){
            if(part.getParent()!=entity)throw new IllegalArgumentException("Mismatched multipart parent");
            if(add)index.put(part.getId(),part);else index.remove(part.getId(),part);
        }
    }
    public static Entity byId(Entity vanilla, Level level,int id){
        return vanilla==null && level instanceof Index index?index.unityPartIndex().get(id):vanilla;
    }
    private static Collection<PartEntity<?>> parts(Level level){return level instanceof Index index?index.unityPartIndex().values():List.of();}
    public static List<Entity> appendUntyped(List<Entity> out,Level level,Entity except,AABB box,Predicate<? super Entity> filter){
        for(var p:parts(level))if(p!=except && p.getParent()!=except && box.intersects(p.getBoundingBox()) && filter.test(p))out.add(p);
        return out;
    }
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

