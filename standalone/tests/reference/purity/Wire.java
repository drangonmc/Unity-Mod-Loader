package qa.unity.purity;

import net.minecraft.commands.Commands;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@net.neoforged.fml.common.Mod("puritywire")
public final class Wire {
    record Label(int value,boolean optional) implements CustomPacketPayload {
        static final Type<Label> BASE=new Type<>(Identifier.parse("puritywire:base")), OPT=new Type<>(Identifier.parse("puritywire:optional"));
        public Type<Label> type(){return optional?OPT:BASE;}
    }
    public Wire(net.neoforged.bus.api.IEventBus bus){
        bus.addListener(RegisterPayloadHandlersEvent.class,event->{
            var registrar=event.registrar("1");
            registrar.playToClient(Label.BASE,ByteBufCodecs.VAR_INT.map(v->new Label(v,false),Label::value),(v,ctx)->System.out.println("PURITY BASE "+v.value));
            if(!java.nio.file.Files.exists(java.nio.file.Path.of(System.getProperty("unity.qa.io","."),"without-optional")))
                registrar.optional().playToClient(Label.OPT,ByteBufCodecs.VAR_INT.map(v->new Label(v,true),Label::value),(v,ctx)->System.out.println("PURITY OPT "+v.value));
        });
        NeoForge.EVENT_BUS.addListener(RegisterBrewingRecipesEvent.class,e->{
            try { e.getBuilder().getClass().getMethod("addRecipe",Ingredient.class,Ingredient.class,ItemStack.class)
                .invoke(e.getBuilder(),Ingredient.of(Items.FLINT),Ingredient.of(Items.EMERALD),new ItemStack(Items.DIAMOND)); }
            catch(Exception err){throw new IllegalStateException(err);}
        });
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class,e->{
            e.getDispatcher().register(Commands.literal("puritycheck").requires(s->s.getEntity()==null).executes(c->{
                var world=c.getSource().getLevel();var a=world.getServer().getPlayerList().getPlayerByName("VolumeA");
                var b=world.getServer().getPlayerList().getPlayerByName("VolumeB");
                if(!world.getChunkSource().chunkMap.getPlayers(a.chunkPosition(),false).contains(b) ||
                   !mc.unity.runtime.EntityPresentation.tracking(a).contains(b)){System.out.println("PURITY waiting");return 0;}
                var pos=a.blockPosition().above(3);var stack=new ItemStack(Items.FLINT);
                var stand=new BrewingStandBlockEntity(pos,Blocks.BREWING_STAND.defaultBlockState());stand.setLevel(world);
                var menu=new BrewingStandMenu(1,a.getInventory());
                if(!stand.canPlaceItem(0,stack)||!menu.getSlot(0).mayPlace(stack)||menu.getSlot(0).mayPlace(new ItemStack(Items.STICK)))throw new AssertionError("custom bottle slots");
                stand.setItem(0,stack);if(stand.canPlaceItem(0,stack))throw new AssertionError("occupied bottle slot");
                var prior=world.getBlockState(pos);
                try{
                    var empty=Blocks.COMPOSTER.defaultBlockState();
                    world.setBlockAndUpdate(pos,empty);
                    var food=new ItemStack(Items.STICK);
                    if(!((ComposterBlock)Blocks.COMPOSTER).getContainer(empty,world,pos).canPlaceItemThroughFace(0,food,net.minecraft.core.Direction.UP))
                        throw new AssertionError("new compostable rejected by hopper");
                    var filled=ComposterBlock.insertItem(a,empty,world,food,pos);
                    if(filled.getValue(ComposterBlock.LEVEL)!=1 || !food.isEmpty())throw new AssertionError("new compostable did not advance");
                }finally{world.setBlockAndUpdate(pos,prior);}
                for(int i=1;i<=6;i++){
                    var opt=new Label(i,true);var base=new Label(i,false);
                    switch(i){
                        case 1->PacketDistributor.sendToPlayersInDimension(world,opt,base);
                        case 2->PacketDistributor.sendToPlayersNear(world,null,a.getX(),a.getY(),a.getZ(),20,opt,base);
                        case 3->PacketDistributor.sendToAllPlayers(opt,base);
                        case 4->PacketDistributor.sendToPlayersTrackingEntity(a,opt,base);
                        case 5->PacketDistributor.sendToPlayersTrackingEntityAndSelf(a,opt,base);
                        case 6->PacketDistributor.sendToPlayersTrackingChunk(world,a.chunkPosition(),opt,base);
                    }
                }
                System.out.println("PURITY sent");return 1;
            }));
        });
    }
}
