package mc.unity.plugins;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;

public final class BlockViews {
    private final BukkitViews views;
    BlockViews(BukkitViews views) {
        this.views = views;
    }
    private record Key(ServerLevel world, BlockPos pos) {}
    static Material material(net.minecraft.resources.Identifier id) {
        if (id.getNamespace().equals("minecraft")) {
            var value = Material.getMaterial(id.getPath().toUpperCase(Locale.ROOT));
            if (value != null)
                return value;
        }
        var modded = Material.matchMaterial(id.toString());
        if (modded != null && modded.getKey().toString().equals(id.toString())) return modded;
        throw Views.unsupported("Material","mapping for " + id);
    }
    public static class Stack extends org.bukkit.inventory.ItemStack {
        private net.minecraft.world.item.ItemStack stack;
        private java.util.function.Consumer<net.minecraft.world.item.ItemStack> replace;
        private final Runnable changed;

        protected Stack(net.minecraft.world.item.ItemStack stack, Runnable changed) {
            super();
            this.stack = stack;
            this.changed = changed;
        }
        static Stack mirror(net.minecraft.world.item.ItemStack stack, Runnable changed) {
            return new Stack(stack, changed);
        }
        static Stack mirror(net.minecraft.world.item.ItemStack stack, Runnable dirty,
                            java.util.function.Consumer<net.minecraft.world.item.ItemStack> setter) {
            Stack view = new Stack(stack, dirty);
            view.replace = setter;
            return view;
        }
        @Override public void setType(Material type) {
            if (type == getType()) return;
            var item = BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse(type.getKey().toString())).orElseThrow();
            stack = stack.transmuteCopy(item, stack.getCount());
            if (replace != null) replace.accept(stack);
            changed.run();
        }
        @Override public org.bukkit.inventory.ItemStack withType(Material type) {
            var copy = clone();
            copy.setType(type);
            return copy;
        }
        @Override public java.util.Map<org.bukkit.enchantments.Enchantment,Integer> getEnchantments() {
            var meta=getItemMeta();
            return meta==null?java.util.Map.of():meta.getEnchants();
        }
        @Override public int getEnchantmentLevel(org.bukkit.enchantments.Enchantment enchantment) {
            return getEnchantments().getOrDefault(enchantment,0);
        }
        @Override public boolean containsEnchantment(org.bukkit.enchantments.Enchantment enchantment) {
            return getEnchantments().containsKey(enchantment);
        }
        @Override public void addUnsafeEnchantment(org.bukkit.enchantments.Enchantment enchantment, int level) {
            var meta=getItemMeta();
            if (meta!=null && meta.addEnchant(enchantment,level,true)) setItemMeta(meta);
        }
        @Override public int removeEnchantment(org.bukkit.enchantments.Enchantment enchantment) {
            var meta=getItemMeta();
            if(meta==null)return 0;
            int previous=meta.getEnchantLevel(enchantment);
            if(meta.removeEnchant(enchantment))setItemMeta(meta);
            return previous;
        }
        @Override public void removeEnchantments(){if(stack.isEmpty())return;
            stack.remove(net.minecraft.core.component.DataComponents.ENCHANTMENTS);changed.run();
        }
        @Override public io.papermc.paper.persistence.PersistentDataContainerView getPersistentDataContainer(){
            return stack.isEmpty()?PersistentTags.detached(new net.minecraft.nbt.CompoundTag()):PersistentTags.item(stack);
        }
        @Override public boolean editPersistentDataContainer(java.util.function.Consumer<org.bukkit.persistence.PersistentDataContainer> editor){
            if(stack.isEmpty())return false;
            var copy=stack.copy();
            editor.accept(PersistentTags.item(copy));
            stack.copyFrom(net.minecraft.core.component.DataComponents.CUSTOM_DATA,copy);
            changed.run();return true;
        }
        @Override public String getTranslationKey(){ return stack.getItem().getDescriptionId(); }
        @Override public String translationKey(){ return getTranslationKey(); }
        @Override public net.kyori.adventure.text.Component effectiveName(){ return Host.active().adventure(stack.getHoverName()); }
        @Override public boolean isRepairableBy(org.bukkit.inventory.ItemStack other){return !stack.isEmpty() && stack.isValidRepairItem(nativeCopy(other));}
        @Override public int getMaxItemUseDuration(org.bukkit.entity.LivingEntity living) {
            return stack.isEmpty()?0:stack.getUseDuration((net.minecraft.world.entity.LivingEntity)(living==null?null:Host.active().views.nativeEntity(living)));
        }
        @Override public List<net.kyori.adventure.text.Component> computeTooltipLines(io.papermc.paper.inventory.tooltip.TooltipContext ctx,org.bukkit.entity.Player player){
            var world=Host.active().game.overworld();
            var viewer=player==null?null:(net.minecraft.world.entity.player.Player)Host.active().views.nativeEntity(player);
            var flags=ctx.isAdvanced()?net.minecraft.world.item.TooltipFlag.Default.ADVANCED:net.minecraft.world.item.TooltipFlag.Default.NORMAL;
            return stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(world),viewer,ctx.isCreative()?flags.asCreative():flags)
                .stream().map(Host.active()::adventure).toList();
        }
        @Override public java.util.Map<String,Object> serialize(){return StackComponents.serialize(stack);}
        @Override public <T>T getData(io.papermc.paper.datacomponent.DataComponentType.Valued<T> key){return StackComponents.get(stack,key);}
        @Override public boolean hasData(io.papermc.paper.datacomponent.DataComponentType key){return stack.has(StackComponents.type(key));}
        @Override public Set<io.papermc.paper.datacomponent.DataComponentType> getDataTypes(){return StackComponents.keys(stack);}
        @Override public <T>void setData(io.papermc.paper.datacomponent.DataComponentType.Valued<T> key,T value){if(stack.isEmpty())return;StackComponents.set(stack,key,value);changed.run();}
        @Override public void setData(io.papermc.paper.datacomponent.DataComponentType.NonValued key){if(stack.isEmpty())return;StackComponents.flag(stack,key);changed.run();}
        @Override public void unsetData(io.papermc.paper.datacomponent.DataComponentType key){if(stack.isEmpty())return;stack.remove(StackComponents.type(key));changed.run();}
        @Override public void resetData(io.papermc.paper.datacomponent.DataComponentType key){if(stack.isEmpty())return;stack.copyFrom(StackComponents.type(key),stack.getPrototype());changed.run();}
        @Override public boolean isDataOverridden(io.papermc.paper.datacomponent.DataComponentType key){return stack.getComponentsPatch().entrySet().stream().anyMatch(e->e.getKey()==StackComponents.type(key));}
        @Override public void copyDataFrom(org.bukkit.inventory.ItemStack other,java.util.function.Predicate<io.papermc.paper.datacomponent.DataComponentType> filter){if(stack.isEmpty())return;
            var from=nativeCopy(other);
            var all=new LinkedHashSet<>(getDataTypes());all.addAll(StackComponents.keys(from));
            for(var key:all)if(filter.test(key))stack.copyFrom(StackComponents.type(key),from);
            changed.run();
        }
        @Override public boolean matchesWithoutData(org.bukkit.inventory.ItemStack other,Set<io.papermc.paper.datacomponent.DataComponentType> excluded,boolean ignoreCount){
            var left=stack.copy();var right=nativeCopy(other);
            if(!ignoreCount && left.getCount()!=right.getCount())return false;
            for(var key:excluded){var type=StackComponents.type(key);left.remove(type);right.remove(type);}
            return net.minecraft.world.item.ItemStack.isSameItemSameComponents(left,right);
        }
        Stack(net.minecraft.world.item.ItemStack original) {
            this(original.copy(), () -> {});
        }
        public static net.minecraft.world.item.ItemStack nativeCopy(org.bukkit.inventory.ItemStack value) {
            if (value == null || value.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
            if (value instanceof Stack own) return own.stack.copy();
            var key = net.minecraft.resources.Identifier.parse(value.getType().getKey().toString());
            var result = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getOptional(key).orElseThrow(), value.getAmount());
            if (value.hasItemMeta()) {
                var meta = StackMeta.from(value.getItemMeta());
                if (meta == null) throw Views.unsupported("ItemStack", "foreign metadata conversion");
                result.applyComponents(meta.item.getComponentsPatch());
            }
            return result;
        }
        public boolean hasItemMeta() { return !stack.getComponentsPatch().isEmpty(); }
        public org.bukkit.inventory.meta.ItemMeta getItemMeta() {
            return stack.isEmpty() ? null : StackMeta.of(stack);
        }
        public boolean setItemMeta(org.bukkit.inventory.meta.ItemMeta value) {
            var result = new net.minecraft.world.item.ItemStack(stack.getItem(), stack.getCount());
            if (value != null) {
                var meta = StackMeta.from(value);
                if (meta == null) return false;
                result.applyComponents(meta.item.getComponentsPatch());
            }
            if (stack.isEmpty()) return false;
            for (var key : stack.getComponentsPatch().entrySet().stream().map(Map.Entry::getKey).toList())
                stack.copyFrom(key, stack.getPrototype());
            stack.applyComponents(result.getComponentsPatch());
            changed.run();
            return true;
        }
        public boolean isSimilar(org.bukkit.inventory.ItemStack other) {
            return other != null && net.minecraft.world.item.ItemStack.isSameItemSameComponents(stack, nativeCopy(other));
        }
        @Override public byte[] serializeAsBytes() {
            try {
                var ops=Host.active().game.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                var tag=(net.minecraft.nbt.CompoundTag)net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops,stack).getOrThrow();
                tag.putInt("DataVersion",net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version());
                var out=new java.io.ByteArrayOutputStream();net.minecraft.nbt.NbtIo.writeCompressed(tag,out);
                return out.toByteArray();
            } catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
        }
        public Material getType() {
            return material(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
        public int getAmount() {
            return stack.getCount();
        }
        public void setAmount(int count) {
            if (stack == net.minecraft.world.item.ItemStack.EMPTY) return;
            stack.setCount(count);
            changed.run();
        }
        public boolean isEmpty() {
            return stack.isEmpty();
        }
        @Override public short getDurability() {
            return (short) stack.getDamageValue();
        }
        @Override public void setDurability(short damage) {
            if (stack.isEmpty()) return;
            stack.setDamageValue(damage);
            changed.run();
        }
        public int getMaxStackSize() {
            return stack.getMaxStackSize();
        }
        public Stack clone() {
            return new Stack(stack);
        }
        public boolean equals(Object other){return other==this || other instanceof org.bukkit.inventory.ItemStack o && getAmount()==o.getAmount() && isSimilar(o);}
        public int hashCode(){return 31*net.minecraft.world.item.ItemStack.hashItemAndComponents(stack)+getAmount();}
        public String toString() {
            return stack.toString();
        }
    }
    Block block(ServerLevel level, BlockPos location) {
        var pos = location.immutable();
        return Views.of(Block.class, pos.toShortString(), new Key(level, pos), (m, a) -> {
            if(m.equals("setType") || m.equals("setBlockData")){
                BlockState next=m.equals("setType")?BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.Identifier.parse(((Material)a[0]).getKey().toString())).orElseThrow().defaultBlockState():
                    net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK),((BlockData)a[0]).getAsString(),false).blockState();
                level.setBlock(pos,next,a.length>1 && Boolean.FALSE.equals(a[1])?net.minecraft.world.level.block.Block.UPDATE_CLIENTS|net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE|net.minecraft.world.level.block.Block.UPDATE_SKIP_ON_PLACE:3);return null;
            }
            if (m.equals("getState"))
                return snapshot(level, pos, level.getBlockState(pos));
            if (m.equals("getRelative")) {
                if (a[0] instanceof BlockFace face) {
                    int n = a.length > 1 ? (int)a[1] : 1;
                    return block(level,
                                 pos.offset(face.getModX() * n, face.getModY() * n, face.getModZ() * n));
                }
                return block(level, pos.offset((int)a[0], (int)a[1], (int)a[2]));
            }
            return query(level, pos, level.getBlockState(pos), m, a);
        });
    }
    org.bukkit.block.BlockState snapshot(ServerLevel level, BlockPos pos, BlockState state) {
        return snapshot(level,pos,new java.util.concurrent.atomic.AtomicReference<>(state));
    }
    org.bukkit.block.BlockState snapshot(ServerLevel level, BlockPos pos, java.util.concurrent.atomic.AtomicReference<BlockState> state) {
        return Views.of(org.bukkit.block.BlockState.class, "snapshot " + pos.toShortString(), (m,a)->switch(m) {
            case "getBlock" -> block(level,pos);
            case "isPlaced" -> true;
            case "setType" -> { state.set(BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.Identifier.parse(((Material)a[0]).getKey().toString())).orElseThrow().defaultBlockState()); yield null; }
            case "setBlockData" -> {
                state.set(net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                    level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK),((BlockData)a[0]).getAsString(),false).blockState());
                yield null;
            }
            default -> query(level,pos,state.get(),m,a);
        });
    }
    private Object query(ServerLevel level, BlockPos pos, BlockState state, String m, Object[] a) {
        return switch (m) {
            case "getWorld" -> views.world(level);
            case "getX" -> pos.getX();
            case "getY" -> pos.getY();
            case "getZ" -> pos.getZ();
            case "getLocation" -> new Location(views.world(level), pos.getX(), pos.getY(), pos.getZ());
            case "getLocation/into" -> {
                var at = (Location)a[0];
                if (at != null) {
                    at.setWorld(views.world(level));
                    at.setX(pos.getX());
                    at.setY(pos.getY());
                    at.setZ(pos.getZ());
                    at.setYaw(0);
                    at.setPitch(0);
                }
                yield at;
            }
            case "getChunk" -> views.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
            case "getType" -> material(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            case "getLightFromBlocks" -> (byte)level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
            case "getLightFromSky" -> (byte)level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
            case "getLightLevel" -> (byte)level.getMaxLocalRawBrightness(pos);
            case "getBlockData" -> data(state);
            case "isPassable" -> state.getCollisionShape(level,pos).isEmpty();
            case "isEmpty" -> state.isAir();
            case "isLiquid" ->
                !state.getFluidState().isEmpty() && state.getBlock() instanceof
                                                        net.minecraft.world.level.block.LiquidBlock;
            default -> throw Views.unsupported("Block", m);
        };
    }
    static BlockData data(BlockState original) {
        var state=new java.util.concurrent.atomic.AtomicReference<>(original);
        var water=net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
        var cauldron=net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL;
        var fluid=net.minecraft.world.level.block.LiquidBlock.LEVEL;
        var levels=original.hasProperty(cauldron)?cauldron:original.hasProperty(fluid)?fluid:null;
        var honey=net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL;
        var facing=original.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)?net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING:net.minecraft.world.level.block.DispenserBlock.FACING;
        Class<? extends BlockData> type=original.hasProperty(honey)?org.bukkit.block.data.type.Beehive.class:original.is(net.minecraft.world.level.block.Blocks.DISPENSER) ? org.bukkit.block.data.type.Dispenser.class :
            original.getBlock() instanceof net.minecraft.world.level.block.SlabBlock ? org.bukkit.block.data.type.Slab.class :
            original.getBlock() instanceof net.minecraft.world.level.block.StairBlock?org.bukkit.block.data.type.Stairs.class:
            original.getBlock() instanceof net.minecraft.world.level.block.ChestBlock?org.bukkit.block.data.type.Chest.class:
            original.hasProperty(water)?org.bukkit.block.data.Waterlogged.class:
            levels!=null?org.bukkit.block.data.Levelled.class:BlockData.class;
        BlockData delegate=Views.of(type,original.toString(),(m,a)->switch(m) {
            case "getMaterial" -> material(BuiltInRegistries.BLOCK.getKey(state.get().getBlock()));
            case "getAsString" -> net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state.get());
            case "getFacing" -> org.bukkit.block.BlockFace.valueOf(state.get().getValue(facing).name());
            case "getFaces" -> facing.getPossibleValues().stream().map(d->BlockFace.valueOf(d.name())).collect(java.util.stream.Collectors.toSet());
            case "getHoneyLevel" -> state.get().getValue(honey);
            case "getMaximumHoneyLevel" -> honey.getPossibleValues().getLast();
            case "setHoneyLevel" -> {state.set(state.get().setValue(honey,(int)a[0]));yield null;}
            case "setFacing" -> {state.set(state.get().setValue(facing,net.minecraft.core.Direction.valueOf(((BlockFace)a[0]).name())));yield null;}
            case "isTriggered" -> state.get().getValue(net.minecraft.world.level.block.DispenserBlock.TRIGGERED);
            case "setTriggered" -> {state.set(state.get().setValue(net.minecraft.world.level.block.DispenserBlock.TRIGGERED,(boolean)a[0]));yield null;}
            case "getShape" -> org.bukkit.block.data.type.Stairs.Shape.valueOf(state.get().getValue(net.minecraft.world.level.block.StairBlock.SHAPE).name());
            case "setShape" -> {state.set(state.get().setValue(net.minecraft.world.level.block.StairBlock.SHAPE,net.minecraft.world.level.block.state.properties.StairsShape.valueOf(((Enum<?>)a[0]).name())));yield null;}
            case "getHalf" -> org.bukkit.block.data.Bisected.Half.valueOf(state.get().getValue(net.minecraft.world.level.block.StairBlock.HALF).name());
            case "setHalf" -> {state.set(state.get().setValue(net.minecraft.world.level.block.StairBlock.HALF,net.minecraft.world.level.block.state.properties.Half.valueOf(((Enum<?>)a[0]).name())));yield null;}
            case "getType" -> type==org.bukkit.block.data.type.Chest.class?org.bukkit.block.data.type.Chest.Type.valueOf(state.get().getValue(net.minecraft.world.level.block.ChestBlock.TYPE).name()):org.bukkit.block.data.type.Slab.Type.valueOf(state.get().getValue(net.minecraft.world.level.block.SlabBlock.TYPE).name());
            case "setType" -> {if(type==org.bukkit.block.data.type.Chest.class)state.set(state.get().setValue(net.minecraft.world.level.block.ChestBlock.TYPE,net.minecraft.world.level.block.state.properties.ChestType.valueOf(((Enum<?>)a[0]).name())));else state.set(state.get().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,net.minecraft.world.level.block.state.properties.SlabType.valueOf(((org.bukkit.block.data.type.Slab.Type)a[0]).name())));yield null;}
            case "getLevel" -> state.get().getValue(levels);
            case "getMaximumLevel" -> levels.getPossibleValues().getLast();
            case "setLevel" -> {state.set(state.get().setValue(levels,(int)a[0]));yield null;}
            case "isWaterlogged" -> state.get().getValue(water);
            case "setWaterlogged" -> {state.set(state.get().setValue(water,(boolean)a[0]));yield null;}
            case "clone" -> data(state.get());
            default -> throw Views.unsupported("BlockData",m);
        });
        return BlockDataFacade.wrap(type,delegate,original,state::get);
    }
}
