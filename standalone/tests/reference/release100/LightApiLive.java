package qa.release100;

import java.util.Collection;
import mc.unity.adapter.forge.GameEvents;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** The light module is checked in a separate world because the 108-mod pack runs the full Fabric API. */
public final class LightApiLive extends JavaPlugin {
    private Collection<ServerPlayer> all, local;
    private final java.util.List<String> rod=new java.util.ArrayList<>();
    private boolean denyCast=true;
    private int glides,leashes,releases;
    private boolean cancelOwnership=true;
    private void movement(ServerPlayer player){
        player.startFallFlying();check(!player.isFallFlying() && glides==1,"denied glide");
        cancelOwnership=false;player.startFallFlying();check(player.isFallFlying(),"allowed glide");
        player.stopFallFlying();check(!player.isFallFlying() && glides==3,"stop glide "+glides);
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var original=player.getMainHandItem();
        var lead=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEAD,2);
        var cow=net.minecraft.world.entity.EntityTypes.COW.create(player.level(),net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        cow.snapTo(player.getX()+1,player.getY(),player.getZ(),0,0);
        check(player.level().addFreshEntity(cow),"cow spawn");
        player.setItemInHand(hand,lead);
        cancelOwnership=true;cow.interact(player,hand,Vec3.ZERO);
        check(cow.getLeashHolder()==null && lead.getCount()==2 && leashes==1,"leash veto "+leashes);
        cancelOwnership=false;cow.interact(player,hand,Vec3.ZERO);
        check(cow.getLeashHolder()==player && lead.getCount()==1 && leashes==2,"leash accepted");
        cancelOwnership=true;cow.interact(player,hand,Vec3.ZERO);
        check(cow.getLeashHolder()==player && releases==1,"untie veto "+releases);
        cancelOwnership=false;cow.interact(player,hand,Vec3.ZERO);
        check(cow.getLeashHolder()==null && releases==2,"untie");
        player.setItemInHand(hand,original);cow.discard();
        System.out.println("U100_MOVEMENT glide="+glides+" leash="+leashes+" unleash="+releases+" leads="+lead.getCount());
    }
    private final Api72 api=new Api72();
    private void fishing(ServerPlayer player){
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var original=player.getMainHandItem();
        var stack=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD);
        player.setItemInHand(hand,stack);
        var level=player.level();
        var denied=stack.use(level,player,hand);
        check(denied==net.minecraft.world.InteractionResult.FAIL && player.fishing==null,"denied cast "+rod);
        denyCast=false;
        stack.use(level,player,hand);
        var hook=player.fishing;
        check(hook!=null && hook.getPlayerOwner()==player,"cast "+rod);
        stack.use(level,player,hand);
        check(player.fishing==null && stack.getDamageValue()==0 &&
            rod.equals(java.util.List.of("FISHING","FISHING","REEL_IN")),"empty reel "+rod);
        player.setItemInHand(hand,original);
        System.out.println("U100_FISHING "+rod+" cancelled=1 damage=0");
    }
    private final InteractionLive interactions=new InteractionLive();
    private final WorldLive worldEvents=new WorldLive();
    @Override public void onEnable(){
        api.install();
        interactions.install();
        worldEvents.install();
        getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener(){
            @org.bukkit.event.EventHandler public void glide(org.bukkit.event.entity.EntityToggleGlideEvent event){
                glides++;event.setCancelled(cancelOwnership);
            }
            @org.bukkit.event.EventHandler public void leash(org.bukkit.event.entity.PlayerLeashEntityEvent event){
                leashes++;event.setCancelled(cancelOwnership);
            }
            @org.bukkit.event.EventHandler public void release(org.bukkit.event.player.PlayerUnleashEntityEvent event){
                releases++;event.setDropLeash(false);event.setCancelled(cancelOwnership);
            }
            @org.bukkit.event.EventHandler public void fishing(org.bukkit.event.player.PlayerFishEvent event){
                if(event.getHook().getShooter()==null)throw new AssertionError("no hook owner");
                rod.add(event.getState().name());
                if(denyCast)event.setCancelled(true);
            }
            @org.bukkit.event.EventHandler public void before(org.bukkit.event.player.AsyncPlayerPreLoginEvent event){
                if(event.getHostname().isBlank())throw new AssertionError("missing handshake hostname");
                event.getPlayerProfile().setProperty(new com.destroystokyo.paper.profile.ProfileProperty("qa-check","ok"));
            }
        },this);
    }
    private BlockApiCache<BlockEntity,Direction> cache;
    private final BlockPos pos = new BlockPos(7,201,7);

    private static void check(boolean value,String label){
        if(!value)throw new AssertionError(label);
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try {
            var level=GameEvents.server().overworld();
            if(args[0].equals("persistence")){worldEvents.persistence();return true;}
            if(args[0].equals("init")){
                check(!mc.unity.adapter.fabric.LoaderView.upstream(),"Expected light Fabric API");
                all=PlayerLookup.all(level.getServer());
                local=PlayerLookup.level(level);
                check(all.isEmpty() && local.isEmpty(),"Unexpected players");
                var lookup=BlockApiLookup.get(Identifier.parse("test:storage"),BlockEntity.class,Direction.class);
                lookup.registerForBlocks((w,p,state,tile,face)->face==Direction.UP ? tile : null,Blocks.BARREL,Blocks.CHEST);
                cache=BlockApiCache.create(lookup,level,pos);
                check(cache.find(Direction.UP)==null,"first miss");
                level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
                var barrel=cache.find(Direction.UP);
                check(barrel!=null && barrel==level.getBlockEntity(pos) && cache.find(Direction.DOWN)==null,"first hit and side");
                level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
                var chest=cache.find(Direction.UP);
                check(chest!=null && chest!=barrel && chest==level.getBlockEntity(pos),"replacement");
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                check(cache.find(Direction.UP)==null && cache.getBlockEntity()==null,"removal");
                var left=Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.ChestType.LEFT);
                var right=left.setValue(net.minecraft.world.level.block.ChestBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.ChestType.RIGHT);
                var second=pos.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left));
                level.setBlock(pos,left,2|16);
                level.setBlock(second,right,2|16);
                var item=net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK;
                for(var at:java.util.List.of(pos,second)){
                    var inventory=item.getCapability(level,at,null,null,Direction.UP);
                    check(inventory!=null && inventory.size()==54,"double chest width");
                }
                var facade=org.bukkit.Bukkit.getWorlds().getFirst().getBlockAt(pos.getX(),pos.getY(),pos.getZ());
                check(!java.lang.reflect.Proxy.isProxyClass(facade.getClass()) && facade.getType()==org.bukkit.Material.CHEST,
                    "live block facade");
                level.setBlockAndUpdate(second,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                getLogger().info("LIGHT71 cache miss create side replace remove PASS double=54 facade=true");
            } else {
                int count=Integer.parseInt(args[0]);
                check(all.size()==count && local.size()==count,"live players "+all.size()+"/"+local.size()+" expected "+count);
                for(var p:all)check(p.getGameProfile().properties().get("qa-check").stream()
                        .anyMatch(prop->prop.value().equals("ok")),"pre-login profile and hostname");
                if(count==2){
                    worldEvents.actions(level);
                    api.run(level,level.getServer().getPlayerList().getPlayerByName("VolumeA"));
                    interactions.run(level,level.getServer().getPlayerList().getPlayerByName("VolumeA"));
                    movement(level.getServer().getPlayerList().getPlayerByName("VolumeA"));
                    fishing(level.getServer().getPlayerList().getPlayerByName("VolumeA"));
                    LightTransfer.run(level,level.getServer().getPlayerList().getPlayerByName("VolumeA"));
                    var center=new BlockPos(10,201,10);
                    check(PlayerLookup.around(level,center,3).size()==2,"integer inclusive radius");
                    check(PlayerLookup.around(level,new Vec3(10,201,10),2.99).size()==1,"vector exclusive outside");
                    check(PlayerLookup.tracking(level,center).size()==2,"tracking chunk");
                }
                if(count==0){api.finish();interactions.finish();}
                getLogger().info("LIGHT71 live="+count+" PASS");
            }
        } catch(RuntimeException|Error ex) {
            getLogger().log(java.util.logging.Level.SEVERE,"Light check failed",ex);
        }
        return true;
    }
}
