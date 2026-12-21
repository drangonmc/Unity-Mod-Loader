/* Copyright Forge Development LLC and NeoForged contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;

public final class CreativeModeTabRegistry {
    private CreativeModeTabRegistry(){}
    private static volatile List<CreativeModeTab> ordered=List.of();
    private static volatile int count=-1;
    public static List<CreativeModeTab> getDefaultTabs(){
        var registry=BuiltInRegistries.CREATIVE_MODE_TAB;
        return java.util.stream.Stream.of("hotbar","search","op_blocks","inventory").map(Identifier::withDefaultNamespace)
            .map(registry::getValue).filter(Objects::nonNull).toList();
    }
    public static CreativeModeTab getTab(Identifier key){return BuiltInRegistries.CREATIVE_MODE_TAB.getValue(key);}
    public static Identifier getName(CreativeModeTab tab){return BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);}
    public static synchronized void sortTabs(){
        var special=getDefaultTabs();
        ordered=mc.unity.core.Content.order(BuiltInRegistries.CREATIVE_MODE_TAB.stream().filter(tab->!special.contains(tab))).toList();
        count=BuiltInRegistries.CREATIVE_MODE_TAB.size();
    }
    public static List<CreativeModeTab> getSortedCreativeModeTabs(){
        if(count!=BuiltInRegistries.CREATIVE_MODE_TAB.size())sortTabs();
        return ordered;
    }
    public static synchronized void clear(){count=-1;ordered=List.of();}
}
