/* Copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common;
import java.util.*;
import mc.unity.adapter.neoforge.DataMaps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.FuelValues;
import net.neoforged.neoforge.registries.datamaps.builtin.*;

public final class DataMapHooks {
    private DataMapHooks(){}
    public static volatile boolean didHaveToFallbackToVanillaMaps;
    private static Map<Block,Block> inverse(boolean wax){
        return Collections.unmodifiableMap(new AbstractMap<Block,Block>(){
            public Set<Entry<Block,Block>> entrySet(){return DataMaps.inverse(wax).entrySet();}
            public Block get(Object key){return DataMaps.inverse(wax).get(key);}
        });
    }
    public static final Map<Block,Block> INVERSE_OXIDIZABLES_DATAMAP=inverse(false);
    public static final Map<Block,Block> INVERSE_WAXABLES_DATAMAP=inverse(true);
    private static Block resolve(Block key,Block value,Map<Block,Block> defaults){
        if(value!=null)return value;
        var original=defaults.get(key);
        if(original!=null)didHaveToFallbackToVanillaMaps=true;
        return original;
    }
    public static Block getNextOxidizedStage(Block block){return resolve(block,DataMaps.oxide(block),WeatheringCopper.NEXT_BY_BLOCK.get());}
    public static Block getPreviousOxidizedStage(Block block){return resolve(block,DataMaps.previous(block,false),WeatheringCopper.PREVIOUS_BY_BLOCK.get());}
    public static Block getBlockWaxed(Block block){return resolve(block,DataMaps.wax(block),HoneycombItem.WAXABLES.get());}
    public static Block getBlockUnwaxed(Block block){return resolve(block,DataMaps.previous(block,true),HoneycombItem.WAX_OFF_BY_BLOCK.get());}
    public static FuelValues populateFuelValues(RegistryAccess registry,FeatureFlagSet features){
        var builder=new FuelValues.Builder(registry,features);
        DataMaps.all(NeoForgeDataMaps.FURNACE_FUELS).forEach((key,value)->
            BuiltInRegistries.ITEM.getOptional(key.identifier()).ifPresent(item->builder.add(item,((FurnaceFuel)value).burnTime())));
        return builder.build();
    }
}
