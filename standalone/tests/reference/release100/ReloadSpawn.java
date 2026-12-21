package qa.release100;

import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.SpawnPlacements.SpawnPredicate;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ReloadSpawn {
    @SuppressWarnings({"unchecked","rawtypes"})
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var row = Class.forName(args[0]);
        var merge=Arrays.stream(row.getDeclaredMethods()).filter(m->m.getName().equals("merge")).findFirst().orElseThrow();
        merge.setAccessible(true);
        var operation=merge.getParameterTypes()[0];
        for(boolean replacement : new boolean[]{false,true}) {
            SpawnPredicate<Entity> allow=(a,b,c,d,e)->true, deny=(a,b,c,d,e)->false;
            var instance=row.getConstructors()[0].newInstance(allow,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING);
            for(String key:List.of("REPLACE","OR","AND")){
                var predicate=key.equals("REPLACE")? (replacement?allow:deny) : key.equals("OR")?allow:deny;
                Object op=operation.isEnum()?Enum.valueOf((Class)operation,key):key;
                merge.invoke(instance,op,predicate,null,null);
            }
            var check=(SpawnPredicate<Entity>)row.getMethod("build").invoke(instance);
            boolean observed=check.test(null,null,null,null,null);
            if(observed!=replacement)throw new AssertionError(args[0]+" replacement="+replacement);
            System.out.println("REPLACE="+replacement+" OR=true AND=false result="+observed);
        }
    }
}
