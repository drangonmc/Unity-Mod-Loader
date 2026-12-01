package net.minecraftforge.event;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn;

public final class ForgeEventFactory {
    public static SpawnGroupData onFinalizeSpawn(Mob mob,ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data){
        if(!FinalizeSpawn.BUS.hasListeners())return mob.finalizeSpawn(level,difficulty,reason,data);
        var event=new FinalizeSpawn(mob,level,mob.getX(),mob.getY(),mob.getZ(),difficulty,reason,data,null,null);
        return FinalizeSpawn.BUS.post(event)?null:mob.finalizeSpawn(level,event.getDifficulty(),reason,event.getSpawnData());
    }
    public static boolean spawner(boolean vanilla,Mob mob,net.minecraft.server.level.ServerLevel level,ValueInput input,BaseSpawner spawner){
        if(!FinalizeSpawn.BUS.hasListeners())return vanilla;
        var event=onFinalizeSpawnSpawner(mob,level,level.getCurrentDifficultyAt(mob.blockPosition()),null,input,spawner);
        if(vanilla && event!=null)mob.finalizeSpawn(level,event.getDifficulty(),EntitySpawnReason.SPAWNER,event.getSpawnData());
        return false;
    }
    public static FinalizeSpawn onFinalizeSpawnSpawner(Mob mob,ServerLevelAccessor level,DifficultyInstance difficulty,SpawnGroupData data,ValueInput tag,BaseSpawner spawner){
        var event=new FinalizeSpawn(mob,level,mob.getX(),mob.getY(),mob.getZ(),difficulty,EntitySpawnReason.SPAWNER,data,tag,spawner);
        return FinalizeSpawn.BUS.post(event)?null:event;
    }
}

