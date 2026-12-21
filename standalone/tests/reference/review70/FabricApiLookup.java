package qa.fabric70;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.lookup.v1.block.*;
import net.fabricmc.fabric.api.lookup.v1.custom.*;
import net.fabricmc.fabric.api.lookup.v1.entity.EntityApiLookup;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;

public final class FabricApiLookup {
    private static final List<String> passed = new ArrayList<>();
    private static final Identifier ID = Identifier.parse("contract:lookup");

    private static void check(String test,boolean ok) {
        if(!ok)throw new AssertionError(test);
        passed.add(test);
    }

    private static void rejects(String test, Class<? extends RuntimeException> type, Runnable action) {
        try {action.run();}
        catch(RuntimeException bad) {check(test,type.isInstance(bad));return;}
        throw new AssertionError("Unexpected acceptance: "+test);
    }

    private static void custom() throws Exception {
        var providers = ApiProviderMap.<String,Integer>create();
        String first=new String("key"), second=new String("key");
        check("provider-absent",providers.get(first)==null);
        check("provider-first",providers.putIfAbsent(first,3)==null);
        check("provider-duplicate",providers.putIfAbsent(first,4)==3 && providers.get(first)==3);
        check("provider-identity",providers.putIfAbsent(second,8)==null && providers.get(first)==3);
        rejects("provider-null-key",NullPointerException.class,()->providers.get(null));
        rejects("provider-null-value",NullPointerException.class,()->providers.putIfAbsent("x",null));
        AtomicInteger created=new AtomicInteger();
        var lookups=ApiLookupMap.create((id,api,ctx)->{created.incrementAndGet();return new Object();});
        var one=lookups.getLookup(ID,String.class,Integer.class);
        check("lookup-same",one==lookups.getLookup(ID,String.class,Integer.class));
        rejects("lookup-api-mismatch",IllegalArgumentException.class,()->lookups.getLookup(ID,Double.class,Integer.class));
        rejects("lookup-context-mismatch",IllegalArgumentException.class,()->lookups.getLookup(ID,String.class,Long.class));
        rejects("lookup-null-id",NullPointerException.class,()->lookups.getLookup(null,String.class,Long.class));
        var snapshot=lookups.iterator();
        var another=Identifier.parse("contract:another");
        try(var threads=Executors.newFixedThreadPool(4)) {
            List<Future<Object>> calls=new ArrayList<>();
            for(int i=0;i<64;i++)calls.add(threads.submit(()->lookups.getLookup(another,Object.class,Void.class)));
            var identity=calls.getFirst().get();
            for(var call:calls)if(call.get()!=identity)throw new AssertionError("racing constructor");
            check("lookup-concurrent",created.get()==2);
        }
        check("lookup-snapshot",snapshot.next()==one && !snapshot.hasNext());
        var old=ApiLookupMap.create((api,ctx)->api.getName()+ctx.getName());
        check("lookup-legacy-factory",old.getLookup(ID,String.class,Integer.class).equals("java.lang.Stringjava.lang.Integer"));
    }

    private static void items() {
        var apple=Items.APPLE.builtInRegistryHolder();
        if(!apple.areComponentsBound())apple.bindComponents(DataComponentMap.EMPTY);
        var stack=new ItemStack(Items.APPLE,7);
        var item=ItemApiLookup.get(ID,String.class,Integer.class);
        check("item-metadata",item.getId().equals(ID) && item.apiClass()==String.class && item.contextClass()==Integer.class);
        check("item-none",item.find(stack,null)==null);
        var calls=new ArrayList<String>();
        item.registerForItems((it,n)->{calls.add("direct");return n==null?null:it.getCount()+"@"+n;},Items.APPLE);
        item.registerForItems((it,n)->"duplicate",Items.APPLE);
        item.registerFallback((it,n)->{calls.add("fallback-1");return null;});
        item.registerFallback((it,n)->{calls.add("fallback-2");return "result";});
        item.registerFallback((it,n)->{throw new AssertionError("late fallback");});
        check("item-priority",item.find(stack,4).equals("7@4") && calls.equals(List.of("direct")));
        calls.clear();
        check("item-fallback",item.find(stack,null).equals("result") && calls.equals(List.of("direct","fallback-1","fallback-2")));
        check("item-direct-access",item.getProvider(Items.APPLE)!=null && item.getProvider(Items.IRON_INGOT)==null);
        var self=ItemApiLookup.get(Identifier.parse("contract:self"),Item.class,Void.class);
        self.registerSelf(Items.APPLE);
        check("item-self",self.find(stack,null)==Items.APPLE);
        rejects("item-self-type",IllegalArgumentException.class,()->item.registerSelf(Items.APPLE));
        rejects("item-no-items",IllegalArgumentException.class,()->item.registerForItems((it,n)->"none"));
        rejects("item-null-stack",NullPointerException.class,()->item.find(null,null));
        rejects("item-null-fallback",NullPointerException.class,()->item.registerFallback(null));
    }

    private static void entities() {
        var lookup=EntityApiLookup.get(ID,String.class,String.class);
        check("entity-metadata",lookup.getId().equals(ID) && lookup.apiClass()==String.class && lookup.contextClass()==String.class);
        lookup.registerForType((pig,ctx)->"first"+ctx,EntityTypes.PIG);
        lookup.registerForTypes((entity,ctx)->"second",EntityTypes.COW,EntityTypes.PIG);
        check("entity-typed-provider",lookup.getProvider(EntityTypes.PIG).find(null,"!").equals("first!"));
        check("entity-multi-provider",lookup.getProvider(EntityTypes.COW).find(null,null).equals("second"));
        check("entity-no-provider",lookup.getProvider(EntityTypes.PLAYER)==null);
        rejects("entity-no-type",IllegalArgumentException.class,()->lookup.registerForTypes((entity,ctx)->"none"));
        rejects("entity-null",NullPointerException.class,()->lookup.find(null,null));
        rejects("entity-null-fallback",NullPointerException.class,()->lookup.registerFallback(null));
    }

    private static void blocks() {
        var lookup=BlockApiLookup.get(ID,String.class,Integer.class);
        check("block-metadata",lookup.getId().equals(ID) && lookup.apiClass()==String.class && lookup.contextClass()==Integer.class);
        lookup.registerForBlocks((l,pos,state,be,n)->"direct"+n,Blocks.CHEST,Blocks.BARREL);
        lookup.registerForBlocks((l,pos,state,be,n)->"duplicate",Blocks.BARREL);
        check("block-first-wins",lookup.getProvider(Blocks.BARREL).find(null,null,null,null,7).equals("direct7"));
        check("block-absent",lookup.getProvider(Blocks.DIRT)==null);
        rejects("block-empty",IllegalArgumentException.class,()->lookup.registerForBlocks((l,pos,state,be,n)->"none"));
        rejects("block-entity-empty",IllegalArgumentException.class,()->lookup.registerForBlockEntities((be,n)->"none"));
        rejects("block-null-level",NullPointerException.class,()->lookup.find(null,BlockPos.ZERO,1));
        rejects("block-null-fallback",NullPointerException.class,()->lookup.registerFallback(null));
        rejects("cache-null-world",NullPointerException.class,()->BlockApiCache.create(lookup,null,BlockPos.ZERO));
        rejects("cache-null-position",NullPointerException.class,()->BlockApiCache.create(lookup,null,null));
    }

    private static void players() {
        rejects("all-no-server",NullPointerException.class,()->PlayerLookup.all(null));
        rejects("level-null",NullPointerException.class,()->PlayerLookup.level(null));
        rejects("tracking-no-entity",NullPointerException.class,()->PlayerLookup.tracking((Entity)null));
        rejects("tracking-no-tile",NullPointerException.class,()->PlayerLookup.tracking((BlockEntity)null));
        rejects("tracking-no-pos",NullPointerException.class,()->PlayerLookup.tracking(null,(BlockPos)null));
        rejects("tracking-no-chunk",NullPointerException.class,()->PlayerLookup.tracking(null,(ChunkPos)null));
        var tile=new ChestBlockEntity(BlockPos.ZERO,Blocks.CHEST.defaultBlockState());
        rejects("tracking-detached-tile",IllegalArgumentException.class,()->PlayerLookup.tracking(tile));
    }

    private static void adapter() throws Exception {
        Class<?> view=Class.forName("mc.unity.adapter.fabric.LoaderView");
        view.getMethod("bootstrap",Path.class,boolean.class,Collection.class).invoke(null,Path.of("."),false,List.of());
        var loader=view.getField("INSTANCE").get(null);
        check("lookup-module",Boolean.TRUE.equals(view.getMethod("isModLoaded",String.class).invoke(loader,"fabric-api-lookup-api-v1")));
        var tile=new ChestBlockEntity(BlockPos.ZERO,Blocks.CHEST.defaultBlockState());
        var block=BlockApiLookup.get(Identifier.parse("contract:self"),BlockEntity.class,Void.class);
        block.registerSelf(BlockEntityTypes.CHEST);
        var provider=block.getProvider(Blocks.CHEST);
        check("self-chest",provider.find(null,BlockPos.ZERO,tile.getBlockState(),tile,null)==tile);
        check("self-absent",provider.find(null,BlockPos.ZERO,tile.getBlockState(),null,null)==null);
        var wrong=BlockApiLookup.get(Identifier.parse("contract:wrong"),String.class,Void.class);
        rejects("self-reject-type",IllegalArgumentException.class,()->wrong.registerSelf(BlockEntityTypes.CHEST));
        wrong.registerForBlockEntity((be,c)->be.getType().toString(),BlockEntityTypes.CHEST);
        check("self-typed-provider",wrong.getProvider(Blocks.CHEST).find(null,BlockPos.ZERO,tile.getBlockState(),tile,null).equals(tile.getType().toString()));
        ((AutoCloseable)loader).close();
        check("session-block-reset",BlockApiLookup.get(ID,String.class,Integer.class).getProvider(Blocks.CHEST)==null);
        check("session-item-reset",ItemApiLookup.get(ID,String.class,Integer.class).getProvider(Items.APPLE)==null);
        check("session-entity-reset",EntityApiLookup.get(ID,String.class,String.class).getProvider(EntityTypes.PIG)==null);
    }

    public static void main(String[] args)throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        custom();items();entities();blocks();players();
        if(args[0].equals("unity"))adapter();
        System.out.println("FABRIC_LOOKUP "+String.join(",",passed));
    }
}
