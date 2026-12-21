package qa.target54;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.core.component.*;
import net.minecraft.data.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.event.*;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.registries.callback.*;

public class CommonChecks {
    static final Identifier ID=Identifier.parse("nativeevents:registry_probe");
    static final ResourceKey<Item> KEY=ResourceKey.create(Registries.ITEM,ID);
    static int adds,bakes;
    static int destroyEvents;
    static final class FontItem extends Item{
        FontItem(Properties properties){super(properties);}
        public boolean onDroppedByPlayer(ItemStack stack,net.minecraft.world.entity.player.Player player){return NativeExtensions.dropping;}
        public int getUseDuration(ItemStack stack,net.minecraft.world.entity.LivingEntity entity){return 80;}
        public void onStopUsing(ItemStack stack,net.minecraft.world.entity.LivingEntity entity,int remaining){
            if(entity==NativeExtensions.user && remaining>0)NativeExtensions.ended++;
        }
        public <T extends net.minecraft.world.entity.LivingEntity> int damageItem(ItemStack stack,int amount,T entity,java.util.function.Consumer<Item> onBreak){
            NativeExtensions.lastWearer=entity;NativeExtensions.damageCallbacks++;return amount-2;
        }
        public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> register){
            register.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions(){
                public net.minecraft.client.gui.Font getFont(ItemStack stack,FontContext ctx){return PresentationChecks.font("FONT FORGE "+ctx);}
            });
        }
    }
    public static void start(IEventBus bus) {
        Gameplay60.install();
        var holder=DeferredHolder.<Item,Item>create(KEY);
        if(holder.isBound())throw new AssertionError("reference bound prematurely");
        bus.addListener(ModifyRegistriesEvent.class,e->{
            var registry=e.getRegistry(Registries.ITEM);
            try {
                Gameplay60.registry(registry);
                var add=Registry.class.getMethod("addCallback",RegistryCallback.class);
                add.invoke(registry,(AddCallback<Item>)(r,id,key,item)->{if(key.equals(KEY)&&r.getId(item)==id)adds++;});
                add.invoke(registry,(BakeCallback<Item>)r->{Gameplay60.baked(r);bakes++;});
            }catch(ReflectiveOperationException err){throw new IllegalStateException(err);}
        });
        bus.addListener(RegisterEvent.class,e->e.register(Registries.BLOCK,ID,()->new NativeExtensions.SignalBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK,ID)))));
        bus.addListener(RegisterEvent.class,e->e.register(Registries.ITEM,ID,()->new FontItem(new Item.Properties().setId(KEY))));
        bus.addListener(ModifyDefaultComponentsEvent.class,e->e.modify(Items.FEATHER,b->b.set(DataComponents.MAX_STACK_SIZE,23)));
        bus.addListener(EntityAttributeModificationEvent.class,e->{
            if(!e.has(EntityTypes.PIG,Attributes.MAX_HEALTH))throw new AssertionError("missing vanilla attributes");
            e.add(EntityTypes.PIG, Attributes.MAX_HEALTH,29);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent.class,e->{
            if(e.getOriginal().is(Items.IRON_PICKAXE))return;
            if(e.getHand()!=net.minecraft.world.InteractionHand.OFF_HAND || !e.getOriginal().is(Items.STICK))
                throw new AssertionError("destroy item arguments");
            destroyEvents++;
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityMobGriefingEvent.class,e->{if(!(e.getEntity() instanceof net.minecraft.world.entity.monster.Ravager))e.setCanGrief(!e.isMobGriefingEnabled());});
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.class,e->{
            if(!(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer player))return;
            int before=destroyEvents;
            EventHooks.onPlayerDestroyItem(player,new ItemStack(Items.STICK),net.minecraft.world.InteractionHand.OFF_HAND);
            boolean vanilla=EventHooks.canEntityGrief(player.level(),null);
            if(before+1!=destroyEvents || EventHooks.canEntityGrief(player.level(),player)==vanilla)
                throw new AssertionError("server event hook result");
            var a=net.minecraft.world.item.crafting.Ingredient.of(Items.DIAMOND,Items.EMERALD);
            var b=net.minecraft.world.item.crafting.Ingredient.of(Items.DIAMOND,Items.IRON_INGOT);
            var intersection=new net.neoforged.neoforge.common.crafting.IntersectionIngredient(List.of(a,b));
            if(!intersection.test(new ItemStack(Items.DIAMOND)) || intersection.test(new ItemStack(Items.EMERALD)))
                throw new AssertionError("intersection membership");
            Gameplay60.joined(player);
            System.out.println("U55 HOOKS original offhand stack and grief override; ingredient intersection tested");
        });
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,e->{
            if(holder.get()!=BuiltInRegistries.ITEM.getValue(ID) || adds!=1 || bakes!=1)throw new AssertionError("lazy reference/callbacks "+adds+"/"+bakes);
            if(DefaultAttributes.getSupplier(EntityTypes.PIG).getBaseValue(Attributes.MAX_HEALTH)!=29)throw new AssertionError("modified attributes");
            if(new ItemStack(Items.FEATHER).getMaxStackSize()!=23)throw new AssertionError("item components");
            System.out.println("U55 COMMON deferred holder add=1 bake=1 maxHealth=29 featherLimit=23");
            try {
                var output=Path.of("generated55");
                var gen=new DataGenerator(output){public void run(){}};
                // The three-argument Unity constructor is test plumbing for a real vanilla generator and world lookup.
                var owner=net.neoforged.fml.ModList.get().getModContainerById("nativeevents").orElseThrow();
                var event=GatherDataEvent.Client.class.getConstructor(net.neoforged.fml.ModContainer.class,DataGenerator.class,CompletableFuture.class)
                    .newInstance(owner,gen,CompletableFuture.completedFuture(e.getServer().registryAccess()));
                GatherDataEvent.class.getMethod("unityResources",Map.class).invoke(event,Map.of(PackType.SERVER_DATA,e.getServer().getResourceManager()));
                if(event.getResourceManager(PackType.SERVER_DATA)!=e.getServer().getResourceManager())throw new AssertionError("resource context");
                var sounds=event.createProvider(out->new SoundDefinitionsProvider(out,"nativeevents"){
                    public void registerSounds(){add(ID,definition().with(sound("minecraft:block/stone/break1")));}
                });
                sounds.run(CachedOutput.NO_CACHE).join();
                String json=Files.readString(output.resolve("assets/nativeevents/sounds.json"));
                if(!json.contains("registry_probe")||!json.contains("stone/break1"))throw new AssertionError(json);
                System.out.println("U55 DATAGEN generated sound definition with world resource context");
            }catch(Exception failure){throw new IllegalStateException(failure);}
        });
    }
}
