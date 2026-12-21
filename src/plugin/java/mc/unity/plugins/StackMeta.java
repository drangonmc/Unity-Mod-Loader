package mc.unity.plugins;

import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Damageable;

/** Detached Bukkit metadata. Keep the native component patch, including mod components, across edits. */
public final class StackMeta implements InvocationHandler {
    final ItemStack item;
    private StackMeta(ItemStack item) { this.item = item.copy(); }

    static ItemMeta of(ItemStack stack) {
        var type=stack.has(DataComponents.POTION_CONTENTS) || stack.is(net.minecraft.world.item.Items.POTION) || stack.is(net.minecraft.world.item.Items.SPLASH_POTION) || stack.is(net.minecraft.world.item.Items.LINGERING_POTION) || stack.is(net.minecraft.world.item.Items.TIPPED_ARROW)?org.bukkit.inventory.meta.PotionMeta.class:
            stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)?org.bukkit.inventory.meta.EnchantmentStorageMeta.class:stack.is(net.minecraft.world.item.Items.PLAYER_HEAD)?org.bukkit.inventory.meta.SkullMeta.class:stack.has(DataComponents.MAX_DAMAGE) ? Damageable.class : ItemMeta.class;
        return (ItemMeta) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, new StackMeta(stack));
    }

    static StackMeta from(ItemMeta meta) {
        return meta != null && Proxy.isProxyClass(meta.getClass()) && Proxy.getInvocationHandler(meta) instanceof StackMeta m ? m : null;
    }

    private static final net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer LEGACY=
        net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.builder().character('§')
            .hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    public static net.minecraft.network.chat.Component fromLegacy(String text) {
        return Host.active().nativeReason(LEGACY.deserialize(text));
    }
    public static String legacy(net.minecraft.network.chat.Component value) {
        return LEGACY.serialize(Host.active().adventure(value));
    }
    private static Set<net.minecraft.core.component.DataComponentType<?>> flagComponents(org.bukkit.inventory.ItemFlag flag) {
        return switch(flag) {
            case HIDE_ATTRIBUTES -> Set.of(DataComponents.ATTRIBUTE_MODIFIERS);
            case HIDE_ENCHANTS -> Set.of(DataComponents.ENCHANTMENTS);
            case HIDE_STORED_ENCHANTS -> Set.of(DataComponents.STORED_ENCHANTMENTS);
            case HIDE_UNBREAKABLE -> Set.of(DataComponents.UNBREAKABLE);
            case HIDE_DYE -> Set.of(DataComponents.DYED_COLOR);
            case HIDE_ARMOR_TRIM -> Set.of(DataComponents.TRIM);
            case HIDE_PLACED_ON -> Set.of(DataComponents.CAN_PLACE_ON);
            case HIDE_DESTROYS -> Set.of(DataComponents.CAN_BREAK);
            case HIDE_ADDITIONAL_TOOLTIP -> Set.of(DataComponents.BANNER_PATTERNS,DataComponents.BEES,
                DataComponents.BLOCK_ENTITY_DATA,DataComponents.BLOCK_STATE,DataComponents.BUNDLE_CONTENTS,
                DataComponents.CHARGED_PROJECTILES,DataComponents.CONTAINER,DataComponents.CONTAINER_LOOT,
                DataComponents.FIREWORK_EXPLOSION,DataComponents.FIREWORKS,DataComponents.INSTRUMENT,
                DataComponents.JUKEBOX_PLAYABLE,DataComponents.MAP_ID,DataComponents.PAINTING_VARIANT,
                DataComponents.POT_DECORATIONS,DataComponents.POTION_CONTENTS,DataComponents.TROPICAL_FISH_PATTERN,
                DataComponents.WRITTEN_BOOK_CONTENT);
        };
    }
    private boolean hasFlag(org.bukkit.inventory.ItemFlag flag){
        return item.getOrDefault(DataComponents.TOOLTIP_DISPLAY,net.minecraft.world.item.component.TooltipDisplay.DEFAULT)
            .hiddenComponents().containsAll(flagComponents(flag));
    }
    public Object invoke(Object self, Method method, Object[] args) throws Throwable {
        var name = item.get(DataComponents.CUSTOM_NAME);
        var lore = item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        String op=method.getName();boolean stored=op.contains("StoredEnchant");String key=op.replace("StoredEnchant","Enchant");
        var component=stored?DataComponents.STORED_ENCHANTMENTS:DataComponents.ENCHANTMENTS;
        var enchantments=item.getOrDefault(component,net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        return switch (key) {
            case "hasOwner"->item.has(DataComponents.PROFILE);
            case "getOwner"->{var p=item.get(DataComponents.PROFILE);yield p==null?null:p.name().orElse(null);}
            case "setOwner"->{if(args[0]==null)item.remove(DataComponents.PROFILE);else item.set(DataComponents.PROFILE,net.minecraft.world.item.component.ResolvableProfile.createUnresolved((String)args[0]));yield true;}
            case "getOwningPlayer"->{var p=item.get(DataComponents.PROFILE);if(p==null)yield null;
                var profile=p.partialProfile();
                yield net.minecraft.util.Util.NIL_UUID.equals(profile.id())?(profile.name().isBlank()?null:org.bukkit.Bukkit.getOfflinePlayer(profile.name())):org.bukkit.Bukkit.getOfflinePlayer(profile.id());}
            case "setOwningPlayer"->{if(args[0]==null)item.remove(DataComponents.PROFILE);else item.set(DataComponents.PROFILE,net.minecraft.world.item.component.ResolvableProfile.createUnresolved(((org.bukkit.OfflinePlayer)args[0]).getUniqueId()));yield true;}
            case "getPlayerProfile","getOwnerProfile"->{var p=item.get(DataComponents.PROFILE);yield p==null?null:LoginProfiles.view(p.partialProfile());}
            case "setPlayerProfile","setOwnerProfile"->{if(args[0]==null)item.remove(DataComponents.PROFILE);else item.set(DataComponents.PROFILE,net.minecraft.world.item.component.ResolvableProfile.createResolved(LoginProfiles.nativeProfile((org.bukkit.profile.PlayerProfile)args[0])));yield null;}
            case "getPersistentDataContainer" -> PersistentTags.item(item);
            case "clone" -> of(item);
            case "displayName","customName" -> {
                if(args==null || args.length==0){var c=item.get(DataComponents.CUSTOM_NAME);yield c==null?null:Host.active().adventure(c);}
                if(args[0]==null)item.remove(DataComponents.CUSTOM_NAME);else item.set(DataComponents.CUSTOM_NAME,Host.active().nativeReason((net.kyori.adventure.text.Component)args[0]));yield null;
            }
            case "hasDisplayName", "hasCustomName" -> name != null;
            case "getDisplayName" -> name == null ? "" : legacy(name);
            case "setDisplayName" -> {
                if (args[0] == null) item.remove(DataComponents.CUSTOM_NAME);
                else item.set(DataComponents.CUSTOM_NAME, fromLegacy((String)args[0]));
                yield null;
            }
            case "hasLore" -> !lore.lines().isEmpty();
            case "getLore" -> lore.lines().isEmpty() ? null : new ArrayList<>(lore.lines().stream().map(StackMeta::legacy).toList());
            case "setLore" -> {
                if(args[0]==null || ((List<?>)args[0]).isEmpty())item.copyFrom(DataComponents.LORE,item.getPrototype());
                else item.set(DataComponents.LORE, new ItemLore(((java.util.List<?>)args[0]).stream().map(x->fromLegacy((String)x)).toList()));
                yield null;
            }
            case "lore" -> {
                if(args==null || args.length==0)yield lore.lines().isEmpty()?null:new ArrayList<>(lore.lines().stream().map(Host.active()::adventure).toList());
                if(args[0]==null || ((List<?>)args[0]).isEmpty())item.copyFrom(DataComponents.LORE,item.getPrototype());
                else item.set(DataComponents.LORE,new ItemLore(((List<net.kyori.adventure.text.Component>)args[0]).stream().map(Host.active()::nativeReason).toList()));
                yield null;
            }
            case "getEnchants" -> {
                var enchants=new LinkedHashMap<org.bukkit.enchantments.Enchantment,Integer>();
                for(var e:enchantments.entrySet())enchants.put(org.bukkit.Registry.ENCHANTMENT.getOrThrow(
                    org.bukkit.NamespacedKey.fromString(e.getKey().unwrapKey().orElseThrow().identifier().toString())),e.getIntValue());
                yield Collections.unmodifiableMap(enchants);
            }
            case "hasEnchant","getEnchantLevel" -> {
                int level=args[0] instanceof BukkitEnchant e?enchantments.getLevel(e.holder):0;
                if(key.equals("hasEnchant"))yield level>0;yield level;
            }
            case "addEnchant","removeEnchant" -> {
                if(!(args[0] instanceof BukkitEnchant e))throw new IllegalArgumentException("Expected a registered enchantment");
                int level=args.length==1?0:(int)args[1];
                if(args.length>1 && level<=0)yield false;
                if(args.length>1 && !(boolean)args[2] && (level<e.getStartLevel() || level>e.getMaxLevel()))yield false;
                int old=enchantments.getLevel(e.holder);if(old==level)yield false;
                var copy=new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(enchantments);
                copy.set(e.holder,level);var updated=copy.toImmutable();
                if(updated.isEmpty())item.copyFrom(component,item.getPrototype());else item.set(component,updated);yield true;
            }
            case "removeEnchantments" -> {item.copyFrom(component,item.getPrototype());yield null;}
            case "hasConflictingEnchant" -> {
                if(!(args[0] instanceof BukkitEnchant candidate))throw new IllegalArgumentException("Expected a registered enchantment");yield enchantments.keySet().stream().anyMatch(h->!h.equals(candidate.holder) && !net.minecraft.world.item.enchantment.Enchantment.areCompatible(h,candidate.holder));
            }
            case "hasEnchants" -> !enchantments.isEmpty();
            case "hasDamage", "hasDamageValue" -> item.getDamageValue() > 0;
            case "getDamage" -> item.getDamageValue();
            case "setDamage" -> { item.setDamageValue((int)args[0]); yield null; }
            case "getCustomModelDataComponent"->new ModelComponent(item.getOrDefault(DataComponents.CUSTOM_MODEL_DATA,net.minecraft.world.item.component.CustomModelData.EMPTY));
            case "setCustomModelDataComponent"->{if(args[0]==null)item.remove(DataComponents.CUSTOM_MODEL_DATA);else item.set(DataComponents.CUSTOM_MODEL_DATA,ModelComponent.nativeData((org.bukkit.inventory.meta.components.CustomModelDataComponent)args[0]));yield null;}
            case "getCustomModelData"->{var c=item.get(DataComponents.CUSTOM_MODEL_DATA);if(c==null || c.floats().isEmpty())throw new IllegalStateException("No custom model data");yield c.floats().getFirst().intValue();}
            case "setCustomModelData"->{if(args[0]==null)item.remove(DataComponents.CUSTOM_MODEL_DATA);else item.set(DataComponents.CUSTOM_MODEL_DATA,new net.minecraft.world.item.component.CustomModelData(List.of(((Integer)args[0]).floatValue()),List.of(),List.of(),List.of()));yield null;}
            case "hasCustomModelData" -> !item.getOrDefault(DataComponents.CUSTOM_MODEL_DATA,net.minecraft.world.item.component.CustomModelData.EMPTY).floats().isEmpty();
            case "hasCustomModelDataComponent" -> item.has(DataComponents.CUSTOM_MODEL_DATA);
            case "setUnbreakable" -> {
                if((boolean)args[0])item.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);
                else item.remove(DataComponents.UNBREAKABLE);
                yield null;
            }
            case "hasItemFlag" -> hasFlag((org.bukkit.inventory.ItemFlag)args[0]);
            case "getItemFlags" -> {
                var flags=EnumSet.noneOf(org.bukkit.inventory.ItemFlag.class);
                for(var f:org.bukkit.inventory.ItemFlag.values())if(hasFlag(f))flags.add(f);
                yield Collections.unmodifiableSet(flags);
            }
            case "addItemFlags","removeItemFlags" -> {
                var display=item.getOrDefault(DataComponents.TOOLTIP_DISPLAY,net.minecraft.world.item.component.TooltipDisplay.DEFAULT);
                for(var flag:(org.bukkit.inventory.ItemFlag[])args[0])
                    for(var type:flagComponents(flag))display=display.withHidden(type,op.equals("addItemFlags"));
                if(display.equals(net.minecraft.world.item.component.TooltipDisplay.DEFAULT))
                    item.copyFrom(DataComponents.TOOLTIP_DISPLAY,item.getPrototype());
                else item.set(DataComponents.TOOLTIP_DISPLAY,display);
                yield null;
            }
            case "isUnbreakable" -> item.has(DataComponents.UNBREAKABLE);
            case "hasItemName" -> item.hasNonDefault(DataComponents.ITEM_NAME);
            case "equals" -> args[0] instanceof ItemMeta m && from(m) instanceof StackMeta other &&
                item.getComponentsPatch().equals(other.item.getComponentsPatch());
            case "hashCode" -> item.getComponentsPatch().hashCode();
            case "toString" -> item.getComponentsPatch().toString();
            default -> {if(method.isDefault())yield InvocationHandler.invokeDefault(self,method,args);if(self instanceof org.bukkit.inventory.meta.PotionMeta)yield PotionMetaView.call(item,op,args);throw Views.unsupported("ItemMeta",op);}
        };
    }
}
