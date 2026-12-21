package qa.review72;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.transfer.v1.storage.*;
import net.fabricmc.fabric.api.transfer.v1.storage.base.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.EventPriority;

/** Observer only. No registrations of blocks, items, inventory handlers or gameplay content. */
public final class Api72 {
    private record Kind(Item item) implements TransferVariant<Item> {
        public boolean isBlank(){return item==Items.AIR;}
        public Item getObject(){return item;}
        public Holder<Item> typeHolder(){return item.builtInRegistryHolder();}
        public DataComponentPatch getComponentsPatch(){return DataComponentPatch.EMPTY;}
        public DataComponentMap getComponents(){return DataComponentMap.EMPTY;}
    }
    private static final class Store extends SingleVariantStorage<Kind> {
        protected Kind getBlankVariant(){return new Kind(Items.AIR);}
        protected long getCapacity(Kind value){return 64;}
    }
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static void storage(){
        var a=new Store();
        var b=new Store();
        var stack=new Kind(Items.STONE);
        try(var outer=Transaction.openOuter()){
            check(a.insert(stack,80,outer)==64,"capacity");
            try(var inner=outer.openNested()){
                check(StorageUtil.move(a,b,k->true,19,inner)==19,"nested transfer");
                inner.commit();
            }
            check(a.amount==45 && b.amount==19,"applied");
        }
        check(a.amount==0 && b.amount==0,"outer abort");
        try(var outer=Transaction.openOuter()){
            a.insert(stack,64,outer);
            try(var inner=outer.openNested()){StorageUtil.move(a,b,k->true,24,inner);}
            check(a.amount==64 && b.amount==0,"inner abort");
            check(StorageUtil.move(a,b,k->true,19,outer)==19,"move");outer.commit();
        }
        check(a.amount==45 && b.amount==19,"retained");
        check(net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants.fromBucketFraction(1,3)==27000,"unit");
    }
    private final List<String> health=new ArrayList<>(),chat=new java.util.concurrent.CopyOnWriteArrayList<>();
    private int forgeCraft,neoCraft,forgeSmelt,neoSmelt,forgeEarn,neoEarn,forgeProgress,neoProgress;
    private int forgeOpen,neoOpen,forgeClose,neoClose,forgeSpawn,neoSpawn;
    private LivingEntity target;
    private boolean veto;
    private ServerPlayer subject;
    private static final BlockPos PISTON=new BlockPos(20,202,20);
    private boolean stopPiston=true;
    private final List<String> piston=new ArrayList<>();
    private Identifier key=Identifier.parse("minecraft:story/root");
    void install(){
        var bus=NeoForge.EVENT_BUS;
        net.minecraftforge.event.level.PistonEvent.Pre.BUS.addListener(
            (java.util.function.Predicate<net.minecraftforge.event.level.PistonEvent.Pre>)e->{
                if(!PISTON.equals(e.getPos()))return false;
                piston.add("forge");
                check(e.getDirection()==Direction.EAST,"direction");
                return stopPiston;
            });
        net.minecraftforge.event.level.PistonEvent.Post.BUS.addListener(e->{if(PISTON.equals(e.getPos()))piston.add("post-f");});
        bus.addListener(EventPriority.NORMAL,true,net.neoforged.neoforge.event.level.PistonEvent.Pre.class,e->{
            if(PISTON.equals(e.getPos()))piston.add(e.isCanceled()?"veto":"neo");
        });
        bus.addListener(net.neoforged.neoforge.event.level.PistonEvent.Post.class,e->{if(PISTON.equals(e.getPos()))piston.add("post-n");});
        LivingHealEvent.BUS.addListener((byte)10,(java.util.function.Predicate<LivingHealEvent>)e->{
            if(e.getEntity()!=target)return false;
            health.add("forge");e.setAmount(e.getAmount()+1);return veto;
        });
        bus.addListener(EventPriority.HIGHEST,true,net.neoforged.neoforge.event.entity.living.LivingHealEvent.class,e->{
            if(e.getEntity()==target){health.add(e.isCanceled()?"cancelled":"high");e.setAmount(e.getAmount()*2);}
        });
        bus.addListener(EventPriority.LOWEST,false,net.neoforged.neoforge.event.entity.living.LivingHealEvent.class,e->{
            if(e.getEntity()==target)health.add("low");
        });
        PlayerEvent.ItemCraftedEvent.BUS.addListener(e->{if(e.getEntity()==subject)forgeCraft++;});
        PlayerEvent.ItemSmeltedEvent.BUS.addListener(e->{if(e.getEntity()==subject)forgeSmelt++;});
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent.class,e->{if(e.getEntity()==subject)neoCraft++;});
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent.class,e->{if(e.getEntity()==subject)neoSmelt++;});
        net.minecraftforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent.BUS.addListener(e->{if(e.getAdvancement().id().equals(key))forgeEarn++;});
        net.minecraftforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.BUS.addListener(e->{if(e.getAdvancement().id().equals(key))forgeProgress++;});
        bus.addListener(net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent.class,e->{if(e.getAdvancement().id().equals(key))neoEarn++;});
        bus.addListener(net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.class,e->{if(e.getAdvancement().id().equals(key))neoProgress++;});
        net.minecraftforge.event.entity.player.PlayerContainerEvent.Open.BUS.addListener(e->forgeOpen++);
        net.minecraftforge.event.entity.player.PlayerContainerEvent.Close.BUS.addListener(e->forgeClose++);
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Open.class,e->neoOpen++);
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close.class,e->neoClose++);
        net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn.BUS.addListener(
            (java.util.function.Consumer<net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn>)e->{
                if(e.getEntity()==target)forgeSpawn++;
            });
        bus.addListener(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent.class,e->{
            if(e.getEntity()==target)neoSpawn++;
        });
        net.minecraftforge.event.ServerChatEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.ServerChatEvent>)e->{
            String text=e.getRawText();if(!text.startsWith("unity72-"))return false;
            chat.add("F"+text);return text.endsWith("red");
        });
        bus.addListener(EventPriority.NORMAL,true,net.neoforged.neoforge.event.ServerChatEvent.class,e->{
            if(!e.getRawText().startsWith("unity72-"))return;
            chat.add(e.isCanceled()?"N-cancel":"N");
            if(e.getRawText().endsWith("green"))e.setMessage(Component.literal("unity72-delivered"));
        });
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((m,p,b)->{
            if(!m.signedContent().startsWith("unity72-"))return true;
            chat.add("allow");return !m.signedContent().endsWith("orange");
        });
        ServerMessageEvents.CHAT_MESSAGE.register((m,p,b)->{
            if(m.signedContent().startsWith("unity72-"))chat.add("delivered");
        });
    }
    void run(ServerLevel level,ServerPlayer player){
        storage();
        var pistonState=Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING,Direction.EAST);
        level.setBlock(PISTON,pistonState,2);
        level.setBlock(PISTON.east(),Blocks.STONE.defaultBlockState(),2);
        level.setBlock(PISTON.west(),Blocks.REDSTONE_BLOCK.defaultBlockState(),2);
        check(!pistonState.triggerEvent(level,PISTON,0,Direction.EAST.get3DDataValue()),"piston cancellation");
        check(level.getBlockState(PISTON.east()).is(Blocks.STONE) && level.isEmptyBlock(PISTON.east(2)),"denied piston changed world");
        stopPiston=false;
        check(pistonState.triggerEvent(level,PISTON,0,Direction.EAST.get3DDataValue()),"allowed piston");
        check(level.getBlockState(PISTON.east(2)).is(Blocks.MOVING_PISTON),"piston destination");
        check(piston.equals(List.of("forge","veto","forge","neo","post-f","post-n")),"piston sequence "+piston);
        System.out.println("U72_PISTON "+piston);
        check(net.neoforged.fml.util.thread.EffectiveSide.get().isServer() &&
              net.minecraftforge.fml.util.thread.EffectiveSide.get().isServer(),"server logical side");
        check(ForgeRegistries.ITEMS.getDelegateOrThrow(Items.APPLE).value()==Items.APPLE,"delegate");
        check(ForgeRegistries.RECIPE_TYPES.getValues().size()==BuiltInRegistries.RECIPE_TYPE.size(),"registries");
        var tags=ForgeRegistries.ITEMS.tags();
        var optional=tags.createOptionalTagKey(Identifier.parse("test:fallback"),Set.of(()->Items.APPLE));
        check(tags.getTag(optional).contains(Items.APPLE) && tags.getReverseTag(Items.APPLE).orElseThrow().containsTag(optional),"tags");
        check(net.neoforged.neoforge.common.DataMapHooks.getNextOxidizedStage(BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:copper_block")))==BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:exposed_copper")),"copper");
        var mob=new net.minecraft.world.entity.monster.zombie.Zombie(EntityTypes.ZOMBIE,level);
        target=mob;
        net.minecraftforge.event.ForgeEventFactory.onFinalizeSpawn(mob,level,level.getCurrentDifficultyAt(player.blockPosition()),EntitySpawnReason.COMMAND,null);
        check(forgeSpawn==1 && neoSpawn==1,"spawn "+forgeSpawn+"/"+neoSpawn);
        mob.setHealth(5);mob.heal(2);check(mob.getHealth()==11,"healing "+mob.getHealth());
        veto=true;mob.heal(3);check(mob.getHealth()==11,"healing veto");
        check(health.equals(List.of("forge","high","low","forge","cancelled")),"order "+health);
        subject=player;
        var craft=new TransientCraftingContainer(player.inventoryMenu,2,2);
        var result=new SimpleContainer(1);
        result.setItem(0,new ItemStack(Items.STICK,2));
        var c=new ResultSlot(player,craft,result,0,0,0);
        c.onTake(player,c.remove(2));
        result.setItem(0,new ItemStack(Items.IRON_INGOT,3));
        var furnace=new FurnaceResultSlot(player,result,0,0,0);
        furnace.onTake(player,furnace.remove(3));
        check(forgeCraft==1 && neoCraft==1 && forgeSmelt==1 && neoSmelt==1,
            "craft/smelt "+forgeCraft+"/"+neoCraft+"/"+forgeSmelt+"/"+neoSmelt);
        player.openMenu(new SimpleMenuProvider((id,bag,p)->ChestMenu.oneRow(id,bag),Component.literal("QA")));
        player.closeContainer();
        check(forgeOpen==1 && neoOpen==1 && forgeClose==1 && neoClose==1,
            "menu "+forgeOpen+"/"+neoOpen+"/"+forgeClose+"/"+neoClose);
        var holder=level.getServer().getAdvancements().get(key);
        var tracker=player.getAdvancements();
        String criterion=holder.value().criteria().keySet().iterator().next();
        tracker.revoke(holder,criterion);
        forgeEarn=neoEarn=forgeProgress=neoProgress=0;
        check(tracker.award(holder,criterion) && !tracker.award(holder,criterion) && tracker.revoke(holder,criterion),"advancement");
        check(forgeEarn==1 && neoEarn==1 && forgeProgress==2 && neoProgress==2,"progress "+forgeEarn+"/"+neoEarn+"/"+forgeProgress+"/"+neoProgress);
        System.out.println("U72_API heal=5/11/11 order="+health+" craft=1/1 smelt=1/1 menu=1/1 advancement=1/2 storage=45/19");
    }
    void finish(){
        check(chat.equals(List.of("Funity72-red","N-cancel","Funity72-orange","N","allow","Funity72-green","N","allow","delivered")),"message flow "+chat);
        System.out.println("U72_MESSAGES "+chat);
    }
}