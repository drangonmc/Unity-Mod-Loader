/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common.extensions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapability;
public interface ILevelExtension {
    String TRANSLATION_PREFIX = "dimension";
    default void registerCapabilityListener(BlockPos pos,net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener listener) {
        if (this instanceof net.minecraft.server.level.ServerLevel level)
            mc.unity.adapter.neoforge.CapabilityChanges.listen(level,pos,listener);
    }
    default void invalidateCapabilities(BlockPos pos) {
        if(this instanceof net.minecraft.server.level.ServerLevel level)mc.unity.adapter.neoforge.CapabilityChanges.changed(level,pos);
    }
    default <T,C> T getCapability(BlockCapability<T,C> capability,BlockPos pos,C context){
        return capability.getCapability((Level)this,pos,null,null,context);
    }
    default <T,C> T getCapability(BlockCapability<T,C> capability,BlockPos pos,BlockState state,BlockEntity entity,C context){
        return capability.getCapability((Level)this,pos,state,entity,context);
    }
    default <T> T getCapability(BlockCapability<T,Void> capability,BlockPos pos){return getCapability(capability,pos,null);}
    default <T> T getCapability(BlockCapability<T,Void> capability,BlockPos pos,BlockState state,BlockEntity entity){return getCapability(capability,pos,state,entity,null);}
}
