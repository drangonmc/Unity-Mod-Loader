package mc.unity.adapter.neoforge;

import com.google.gson.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import mc.unity.core.ReloadTags;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.*;
import net.minecraft.tags.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.common.util.ConcatenatedListView;
import net.neoforged.neoforge.common.util.MutableHashedLinkedMap;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.*;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

public class ReloadChecks {
    private static final Map<String,Object> observations=new TreeMap<>();
    private static void check(String key, Object actual, Object expected){
        if(!Objects.equals(actual,expected))throw new AssertionError(key+" "+actual+" != "+expected);
        if(observations.put(key,actual)!=null)throw new AssertionError(key);
    }
    private static List<String> keys(MutableHashedLinkedMap<String,Integer> map) {
        var keys=new ArrayList<String>();
        for(var entry:map){
            if(keys.size()>6)throw new AssertionError("Linked map cycle");
            keys.add(entry.getKey());
        }
        return keys;
    }
    private static void collections(){
        var map=new MutableHashedLinkedMap<String,Integer>();
        map.put("a",1);map.putAfter("a","b",2);map.put("c",3);
        check("map.tail",keys(map),List.of("a","b","c"));
        check("map.headValue",map.putFirst("a",4),1);
        check("map.beforeValue",map.putBefore("b","b",5),2);
        check("map.afterValue",map.putAfter("c","c",6),3);
        check("map.self",keys(map),List.of("a","b","c"));
        map.putAfter("c","a",7);map.put("d",8);
        check("map.moveTail",keys(map),List.of("b","c","a","d"));
        var empty=List.<Integer>of();
        var list=ConcatenatedListView.of(empty,List.of(1,2,1),empty,List.of(2,3),empty,empty);
        check("list.lastIndex",list.lastIndexOf(2),3);
        check("list.earlier",list.lastIndexOf(1),2);
        check("list.absent",list.lastIndexOf(7),-1);
        var visited=new ArrayList<Integer>();
        for(int i:list)visited.add(i);
        check("list.trailing",visited,List.of(1,2,1,2,3));
        check("list.empty",ConcatenatedListView.of(empty,empty).iterator().hasNext(),false);
    }
    private static void listeners(){
        var holder=new CapabilityListenerHolder();
        var fired=new AtomicInteger();
        var added=new AtomicInteger();
        var pos=BlockPos.ZERO;
        ICapabilityInvalidationListener next=()->{added.incrementAndGet();return false;};
        ICapabilityInvalidationListener original=()->{
            fired.incrementAndGet();
            holder.invalidatePos(pos);
            holder.addListener(pos,next);
            return false;
        };
        holder.addListener(pos,original);
        holder.invalidatePos(pos);
        check("listener.reentrant",fired.get(),1);
        check("listener.deferred",added.get(),0);
        holder.invalidatePos(pos);
        check("listener.new",added.get(),1);
        ICapabilityInvalidationListener group=()->{
            holder.addListener(pos.east(),next);
            holder.invalidateChunk(new ChunkPos(0,0));
            return false;
        };
        holder.addListener(pos,group);
        holder.invalidateChunk(new ChunkPos(0,0));
        holder.invalidateChunk(new ChunkPos(0,0));
        check("listener.chunkReentry",added.get(),2);
        java.lang.ref.Reference.reachabilityFence(List.of(next,original,group));
    }
    private static Registry.PendingTags<Fluid> pending(TagKey<Fluid> key,Fluid fluid){
        return BuiltInRegistries.FLUID.prepareTagReload(new TagLoader.LoadResult<>(Registries.FLUID,
            Map.of(key,List.of(fluid.builtInRegistryHolder()))));
    }
    private static void tags(RegistryAccess access) {
        var key=TagKey.create(Registries.FLUID,Identifier.parse("qa:flow"));
        var first=pending(key,Fluids.WATER);
        var named=first.lookup().getOrThrow(key);
        check("tags.unbound",named.isBound(),false);
        var strict=new DataComponentFluidIngredient(named,DataComponentExactPredicate.builder().build(),true);
        var partial=new DataComponentFluidIngredient(named,DataComponentExactPredicate.builder().build(),false);
        check("fluid.constructBeforeBind",strict.fluids().size(),0);
        var water=new FluidStack(Fluids.WATER,1000);
        var lava=new FluidStack(Fluids.LAVA,1000);
        check("fluid.unbound",strict.test(water),false);
        first.apply();
        check("fluid.firstMatch",strict.test(water),true);
        check("fluid.firstView",strict.fluids().size(),1);
        var second=pending(key,Fluids.LAVA);
        var ctx=new ConditionContext(List.of(second),access,access,FeatureFlags.VANILLA_SET);
        check("tags.pending",ctx.getTag(key).contains(Fluids.LAVA.builtInRegistryHolder()),true);
        check("tags.noOldValue",ctx.getTag(key).contains(Fluids.WATER.builtInRegistryHolder()),false);
        check("tags.present",ctx.isTagLoaded(key),true);
        var layer=new LayeredRegistryAccess<>(List.of("current")).replaceFrom("current",access.freeze());
        var manager=manager("{}");
        ConditionalData.bind(manager,layer,List.of(second),FeatureFlags.VANILLA_SET);
        check("tags.shared",ConditionalData.tags(manager,access).getTag(key).contains(Fluids.LAVA.builtInRegistryHolder()),true);
        second.apply();
        check("fluid.oldMatch",strict.test(water),false);
        check("fluid.newMatch",strict.test(lava),true);
        check("fluid.partial",partial.test(lava),true);
        check("fluid.secondView",strict.fluids().getFirst().value()==Fluids.LAVA,true);
        check("fluid.unique",IntersectionFluidIngredient.of(strict,partial).fluids().size(),1);
        ctx.clear();ConditionalData.clear();
    }
    private static ResourceManager manager(String payload){
        var pack=(PackResources)Proxy.newProxyInstance(ReloadChecks.class.getClassLoader(),new Class<?>[]{PackResources.class},
            (ignored,m,args)->m.getName().equals("packId")?"qa":null);
        var resource=new Resource(pack,()->new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8)));
        return (ResourceManager)Proxy.newProxyInstance(ReloadChecks.class.getClassLoader(),new Class<?>[]{ResourceManager.class},
            (self,m,args)->switch(m.getName()){
                case "getResourceStack" -> List.of(resource);
                case "listResourceStacks","listResources" -> Map.of();
                case "hashCode" -> System.identityHashCode(self);
                case "equals" -> args[0]==self;
                default -> throw new UnsupportedOperationException(m.getName());
            });
    }
    private record Subtract(int amount) implements net.neoforged.neoforge.registries.datamaps.DataMapValueRemover<net.minecraft.world.item.Item,Integer> {
        public Optional<Integer> remove(Integer value,Registry<net.minecraft.world.item.Item> registry,
                com.mojang.datafixers.util.Either<TagKey<net.minecraft.world.item.Item>,ResourceKey<net.minecraft.world.item.Item>> source,
                net.minecraft.world.item.Item item){
            if(source.right().isEmpty() || item!=Items.BREAD)throw new AssertionError("wrong removal source");
            return Optional.of(value-amount);
        }
    }
    private static void conditions(RegistryAccess access) throws Exception {
        NeoForgeRegistries.initialize();
        var codecs=(MappedRegistry<?>)NeoForgeRegistries.CONDITION_SERIALIZERS;
        codecs.bindAllTagsToEmpty();
        codecs.freeze();
        var ops=access.createSerializationContext(JsonOps.INSTANCE);
        var ctx=new ConditionContext(List.of(),access,access,FeatureFlags.VANILLA_SET);
        for(String type:List.of("true","false","item_exists")){
            var o=new JsonObject();o.addProperty("type","neoforge:"+type);
            if(type.equals("item_exists"))o.addProperty("item","minecraft:apple");
            check("codec."+type,ICondition.CODEC.parse(ops,o).getOrThrow().test(ctx),!type.equals("false"));
        }
        String missing="""
            {"neoforge:conditions":[{"type":"neoforge:tag_empty","registry":"qa:absent","tag":"qa:missing"}]}
            """;
        check("condition.unknownRegistry",ConditionalData.allows(JsonParser.parseString(missing).getAsJsonObject(),manager("{}"),"neoforge:conditions"),true);
        var key=TagKey.create(Registries.ITEM,Identifier.parse("qa:targets"));
        var registry=BuiltInRegistries.ITEM;
        var original=registry.prepareTagReload(new TagLoader.LoadResult<>(Registries.ITEM,Map.of(key,List.of(Items.APPLE.builtInRegistryHolder()))));
        original.apply();
        var next=registry.prepareTagReload(new TagLoader.LoadResult<>(Registries.ITEM,Map.of(key,List.of(Items.BREAD.builtInRegistryHolder()))));
        var manager=manager("""
            {"values":{"#qa:targets":7,"minecraft:stone":3,"minecraft:stick":4},
             "remove":[{"key":"minecraft:stone","conditions":[{"type":"neoforge:true"}]},
                       {"key":"minecraft:stick","conditions":[{"type":"neoforge:false"}]}]}
            """);
        var layer=new LayeredRegistryAccess<>(List.of("current")).replaceFrom("current",access.freeze());
        ConditionalData.bind(manager,layer,List.of(next),FeatureFlags.VANILLA_SET);
        var kind=DataMapType.builder(Identifier.parse("qa:map"),Registries.ITEM,Codec.INT).synced(Codec.INT,true).build();
        var load=DataMaps.class.getDeclaredMethod("load",DataMapType.class,RegistryAccess.class,ResourceManager.class,ConditionalData.Tags.class,Map.class,JsonArray.class);
        load.setAccessible(true);
        var values=new HashMap<DataMapType<?,?>,Map<ResourceKey<?>,Object>>();
        var json=new JsonArray();
        load.invoke(null,kind,access,manager,ConditionalData.tags(manager,access),values,json);
        var entries=values.get(kind);
        check("maps.newTag",entries.get(Items.BREAD.builtInRegistryHolder().key()),7);
        check("maps.noOldTag",entries.containsKey(Items.APPLE.builtInRegistryHolder().key()),false);
        check("maps.trueRemoval",entries.containsKey(Items.STONE.builtInRegistryHolder().key()),false);
        check("maps.falseRemoval",entries.get(Items.STICK.builtInRegistryHolder().key()),4);
        var advanced=net.neoforged.neoforge.registries.datamaps.AdvancedDataMapType.builder(
            Identifier.parse("qa:advanced"),Registries.ITEM,Codec.INT)
            .merger((r,first,a,second,b)->{
                if(first.left().isEmpty() || second.right().isEmpty())throw new AssertionError("wrong merge keys");
                return a+b;
            }).remover(Codec.INT.xmap(Subtract::new,Subtract::amount)).build();
        var pack=manager("""
            {"values":{"#qa:targets":7,"minecraft:bread":5,"minecraft:apple":8},
            "remove":[{"key":"minecraft:bread","remover":2},"minecraft:apple"]}
            """);
        ConditionalData.bind(pack,layer,List.of(next),FeatureFlags.VANILLA_SET);
        load.invoke(null,advanced,access,pack,ConditionalData.tags(pack,access),values,new JsonArray());
        check("maps.mergeThenRemove",values.get(advanced).get(Items.BREAD.builtInRegistryHolder().key()),10);
        check("maps.removeWhole",values.get(advanced).containsKey(Items.APPLE.builtInRegistryHolder().key()),false);
        var override=manager("""
            {"values":{"#qa:targets":7,"minecraft:bread":{"replace":true,"value":5}}}
            """);
        ConditionalData.bind(override,layer,List.of(next),FeatureFlags.VANILLA_SET);
        load.invoke(null,advanced,access,override,ConditionalData.tags(override,access),values,new JsonArray());
        check("maps.replace",values.get(advanced).get(Items.BREAD.builtInRegistryHolder().key()),5);
        net.minecraftforge.registries.ForgeRegistries.installConditions();
        var forgeRegistry=(MappedRegistry<?>)mc.unity.core.Content.registry(net.minecraftforge.registries.ForgeRegistries.Keys.CONDITION_SERIALIZERS);
        forgeRegistry.bindAllTagsToEmpty();forgeRegistry.freeze();
        var forge=new net.minecraftforge.common.crafting.conditions.ConditionContext(List.of(next));
        var tag=new net.minecraftforge.common.crafting.conditions.TagEmptyCondition(key);
        var codec=net.minecraftforge.common.crafting.conditions.ICondition.CODEC;
        var encoded=codec.encodeStart(forge.wrap(JsonOps.INSTANCE),tag).getOrThrow();
        check("forge.pendingTag",codec.parse(forge.wrap(JsonOps.INSTANCE),encoded).getOrThrow().test(forge,JsonOps.INSTANCE),false);
        check("forge.singular",ConditionalData.allows(JsonParser.parseString("""
            {"forge:condition":{"type":"forge:false"}}
            """).getAsJsonObject(),pack,"forge:conditions"),false);
    }
    private static void wire(RegistryAccess access) {
        byte[] data=new byte[720000];new Random(1919).nextBytes(data);
        var all=new JsonArray();
        var first=new JsonObject();first.addProperty("id","qa:large");first.addProperty("bytes",Base64.getEncoder().encodeToString(data));all.add(first);
        var second=new JsonObject();second.addProperty("id","qa:second");all.add(second);
        var parts=DataMapWire.encode(all);
        check("wire.fragmented",parts.size()>10,true);
        var receiver=new DataMapWire.Receiver();
        boolean rejected=false;
        try{receiver.accept(parts.get(1));}catch(IllegalArgumentException expected){rejected=true;}
        check("wire.sequence",rejected,true);
        JsonArray complete=null;
        for(var part:parts){
            if(complete!=null)throw new AssertionError("Early publish");
            var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),access);
            try{
                DataMapWire.CODEC.encode(buf,part);
                if(buf.readableBytes()>DataMapWire.PART+32)throw new AssertionError("Excessive frame");
                complete=receiver.accept(DataMapWire.CODEC.decode(buf));
                if(buf.isReadable())throw new AssertionError("Trailing data");
            }finally{buf.release();}
        }
        check("wire.complete",all.equals(complete),true);
    }
    @SuppressWarnings("unchecked")
    private static void refunds() throws Exception {
        var holder=Items.APPLE.builtInRegistryHolder();
        if(!holder.areComponentsBound())holder.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE,64).build());
        var merge=mc.unity.runtime.ProtectionHooks.class.getDeclaredMethod("mergeRefund",List.class,ItemStack.class);
        merge.setAccessible(true);
        var original=List.of(new ItemStack(Items.APPLE,61));
        var fresh=new ItemStack(Items.APPLE,8);
        var result=(List<ItemStack>)merge.invoke(null,original,fresh);
        check("refund.preservedSource",original.getFirst().getCount(),61);
        check("refund.preservedOffered",fresh.getCount(),8);
        check("refund.merged",result.getFirst().getCount(),64);
        check("refund.remainder",result.getLast().getCount(),5);
        var incompatible=new ItemStack(Items.APPLE,1);
        incompatible.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Named"));
        result=(List<ItemStack>)merge.invoke(null,result,incompatible);
        check("refund.distinctComponents",result.size(),3);
        boolean blocked=false;
        try { merge.invoke(null,Collections.nCopies(36,new ItemStack(Items.APPLE,64)),fresh); }
        catch(java.lang.reflect.InvocationTargetException ex){blocked=ex.getCause() instanceof IllegalStateException;}
        check("refund.bounded",blocked,true);
    }
    private static void optionalBlockLoot(){
        var id=Identifier.parse("test:loot_table/blocks/optional.json");
        var pack=(PackResources)Proxy.newProxyInstance(ReloadChecks.class.getClassLoader(),new Class<?>[]{PackResources.class},
            (ignored,m,args)->m.getName().equals("packId")?"unity/test":null);
        var missing=new Resource(pack,()->new ByteArrayInputStream("""
            {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"test:optional"}]}]}
            """.getBytes(StandardCharsets.UTF_8)));
        var valid=new Resource(pack,()->new ByteArrayInputStream("""
            {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:stone"}]}]}
            """.getBytes(StandardCharsets.UTF_8)));
        var manager=manager("{}");
        check("loot.absentSelfDrop",ConditionalData.select(Map.of(id,missing),manager).isEmpty(),true);
        check("loot.validOtherItem",ConditionalData.select(Map.of(id,valid),manager).get(id)==valid,true);
        var custom=Identifier.parse("test:loot_table/blocks/other.json");
        check("loot.noForeignSuppression",ConditionalData.select(Map.of(custom,missing),manager).containsKey(custom),true);
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        for(var fluid:List.of(Fluids.WATER,Fluids.LAVA)){
            var holder=fluid.builtInRegistryHolder();
            if(!holder.areComponentsBound())holder.bindComponents(DataComponentMap.EMPTY);
        }
        var access=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        collections();listeners();tags(access);conditions(access);wire(access);refunds();optionalBlockLoot();
        Files.writeString(Path.of(args[0]),new Gson().toJson(observations));
    }
}
