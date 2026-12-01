/* Copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.event.entity.living;
import net.minecraft.world.entity.*;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
public abstract class MobSpawnEvent extends MutableEvent implements EntityEvent {
    private final Mob entity;
    private final ServerLevelAccessor level;
    private final double x;
    private final double y;
    private final double z;

    
    protected MobSpawnEvent(Mob mob, ServerLevelAccessor level, double x, double y, double z) {
        this.entity = mob;
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public Mob getEntity() {
        return entity;
    }

    
    public ServerLevelAccessor getLevel() {
        return this.level;
    }

    
    public double getX() {
        return this.x;
    }

    
    public double getY() {
        return this.y;
    }

    
    public double getZ() {
        return this.z;
    }
    public static final class FinalizeSpawn extends MobSpawnEvent implements Cancellable {
        public static final CancellableEventBus<FinalizeSpawn> BUS = CancellableEventBus.create(FinalizeSpawn.class);

        private final EntitySpawnReason spawnReason;
        
        private final BaseSpawner spawner;

        private DifficultyInstance difficulty;
        
        private SpawnGroupData spawnData;
        
        private ValueInput spawnTag;

        
        
        public FinalizeSpawn(Mob entity, ServerLevelAccessor level, double x, double y, double z, DifficultyInstance difficulty, EntitySpawnReason spawnReason,  SpawnGroupData spawnData,  ValueInput spawnTag,  BaseSpawner spawner) {
            super(entity, level, x, y, z);
            this.difficulty = difficulty;
            this.spawnReason = spawnReason;
            this.spawnData = spawnData;
            this.spawnTag = spawnTag;
            this.spawner = spawner;
        }

        
        public DifficultyInstance getDifficulty() {
            return this.difficulty;
        }

        
        public void setDifficulty(DifficultyInstance inst) {
            this.difficulty = inst;
        }

        
        public EntitySpawnReason getSpawnReason() {
            return this.spawnReason;
        }

        
        
        public SpawnGroupData getSpawnData() {
            return this.spawnData;
        }

        
        public void setSpawnData( SpawnGroupData data) {
            this.spawnData = data;
        }

        
        
        public ValueInput getSpawnTag() {
            return this.spawnTag;
        }

        
        public void setSpawnTag( ValueInput tag) {
            this.spawnTag = tag;
        }

        
        
        public BaseSpawner getSpawner() {
            return spawner;
        }

        
        public void setSpawnCancelled(boolean cancel) {
            ((mc.unity.adapter.forge.SpawnHooks.Mark)this.getEntity()).unityCancelSpawn(cancel);
        }

        
        public boolean isSpawnCancelled() {
            return ((mc.unity.adapter.forge.SpawnHooks.Mark)this.getEntity()).unitySpawnCancelled();
        }
    }
}
