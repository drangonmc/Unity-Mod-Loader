package mc.unity.plugins;
import org.bukkit.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.*;

final class StatsView {
    @SuppressWarnings({"rawtypes","unchecked"}) static int read(ServerPlayer player,Object[] args){
        var stat=(Statistic)args[0];
        String name=switch(stat.name()){
                case "ARMOR_CLEANED" -> "CLEAN_ARMOR";
                case "BANNER_CLEANED" -> "CLEAN_BANNER";
                case "DROP_COUNT" -> "DROP";
                case "CAKE_SLICES_EATEN" -> "EAT_CAKE_SLICE";
                case "ITEM_ENCHANTED" -> "ENCHANT_ITEM";
                case "CAULDRON_FILLED" -> "FILL_CAULDRON";
                case "DISPENSER_INSPECTED" -> "INSPECT_DISPENSER";
                case "DROPPER_INSPECTED" -> "INSPECT_DROPPER";
                case "HOPPER_INSPECTED" -> "INSPECT_HOPPER";
                case "BEACON_INTERACTION" -> "INTERACT_WITH_BEACON";
                case "BREWINGSTAND_INTERACTION" -> "INTERACT_WITH_BREWINGSTAND";
                case "CRAFTING_TABLE_INTERACTION" -> "INTERACT_WITH_CRAFTING_TABLE";
                case "FURNACE_INTERACTION" -> "INTERACT_WITH_FURNACE";
                case "CHEST_OPENED" -> "OPEN_CHEST";
                case "ENDERCHEST_OPENED" -> "OPEN_ENDERCHEST";
                case "SHULKER_BOX_OPENED" -> "OPEN_SHULKER_BOX";
                case "NOTEBLOCK_PLAYED" -> "PLAY_NOTEBLOCK";
                case "RECORD_PLAYED" -> "PLAY_RECORD";
                case "PLAY_ONE_MINUTE" -> "PLAY_TIME";
                case "FLOWER_POTTED" -> "POT_FLOWER";
                case "SNEAK_TIME" -> "CROUCH_TIME";
                case "TRAPPED_CHEST_TRIGGERED" -> "TRIGGER_TRAPPED_CHEST";
                case "NOTEBLOCK_TUNED" -> "TUNE_NOTEBLOCK";
                case "CAULDRON_USED" -> "USE_CAULDRON";
                default -> stat.name();
        };
        String typed=switch(stat.name()){
            case "BREAK_ITEM"->"broken";case "CRAFT_ITEM"->"crafted";case "DROP"->"dropped";case "KILL_ENTITY"->"killed";
            case "ENTITY_KILLED_BY"->"killed_by";case "MINE_BLOCK"->"mined";case "PICKUP"->"picked_up";case "USE_ITEM"->"used";default->null;
        };
        Object constant;
        try{constant=typed==null?Stats.class.getField(name).get(null):BuiltInRegistries.STAT_TYPE.getOptional(Identifier.withDefaultNamespace(typed)).orElseThrow();}catch(ReflectiveOperationException ex){throw new IllegalArgumentException("Unknown statistic "+stat,ex);}
        if(constant instanceof Identifier id && args.length==1)return player.getStats().getValue(Stats.CUSTOM.get(id));
        if(!(constant instanceof StatType type) || args.length!=2 || !(args[1] instanceof Keyed keyed))throw new IllegalArgumentException("Missing statistic subtype for "+stat);
        var id=Identifier.parse(keyed.getKey().toString());
        Object value=type.getRegistry().getOptional(id).orElse(null);
        if(value==null)throw new IllegalArgumentException("Unknown statistic subtype "+id);
        return player.getStats().getValue(type.get(value));
    }
}
