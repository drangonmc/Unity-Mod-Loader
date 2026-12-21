package qa.release100;

import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class BukkitProbe extends JavaPlugin implements Listener {
    private boolean active, keep;
    private final PublicEvents events=new PublicEvents(this);
    @Override public void onEnable(){getServer().getPluginManager().registerEvents(this,this);getServer().getPluginManager().registerEvents(events,this);}
    static void check(boolean ok,String label){if(!ok)throw new IllegalStateException(label);}
    @EventHandler public void death(PlayerDeathEvent event){
        if(active)event.setKeepInventory(keep);
    }
    @EventHandler public void mobDeath(EntityDeathEvent event){
        if(event.getEntity() instanceof org.bukkit.entity.Player)return;
        event.getDrops().clear();
        event.getDrops().add(ItemStack.of(Material.GOLD_INGOT,3));
        getLogger().info("B71_MOB_DEATH drops=3");
    }
    @EventHandler public void damage(EntityDamageEvent event){
        var freeze=EntityDamageEvent.DamageModifier.FREEZING;
        if(event.getCause()==EntityDamageEvent.DamageCause.FREEZE)
            getLogger().info("B71_FREEZE base="+event.getDamage()+" freeze="+(event.isApplicable(freeze)?event.getDamage(freeze):0)+" final="+event.getFinalDamage());
    }
    @EventHandler public void target(EntityTargetEvent event){
        if(event.getTarget()!=null){event.setCancelled(true);getLogger().info("B71_TARGET cancelled=true");}
    }
    @EventHandler public void pickup(EntityPickupItemEvent event){
        event.setCancelled(true);getLogger().info("B71_PICKUP cancelled=true");
    }
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        String name=args[0];
        try {
            switch(name){
                case "arm" -> events.arm();
                case "state" -> events.state();
                case "report" -> events.report();
                case "items" -> {
                    var original=ItemStack.of(Material.STONE);
                    var stack=original.clone();
                    var meta=stack.getItemMeta();
                    meta.setLore(List.of("one"));stack.setItemMeta(meta);
                    meta=stack.getItemMeta();meta.setLore(null);stack.setItemMeta(meta);
                    check(!stack.hasItemMeta() && stack.isSimilar(original),"lore patch");
                    var pdc=new NamespacedKey(this,"once");
                    meta=stack.getItemMeta();meta.getPersistentDataContainer().set(pdc,PersistentDataType.INTEGER,3);stack.setItemMeta(meta);
                    meta=stack.getItemMeta();meta.getPersistentDataContainer().remove(pdc);stack.setItemMeta(meta);
                    check(!stack.hasItemMeta() && stack.isSimilar(original),"PDC patch");
                    stack.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.UNBREAKING,1);
                    stack.removeEnchantment(org.bukkit.enchantments.Enchantment.UNBREAKING);
                    check(!stack.hasItemMeta() && stack.isSimilar(original),"enchantment patch");
                    var tool=ItemStack.of(Material.IRON_PICKAXE);
                    meta=tool.getItemMeta();
                    meta.setUnbreakable(true);meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                    tool.setItemMeta(meta);
                    meta=tool.getItemMeta();
                    check(meta instanceof org.bukkit.inventory.meta.Damageable && meta.isUnbreakable() && meta.hasItemFlag(ItemFlag.HIDE_ENCHANTS),"damageable/flags");
                    meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);meta.setUnbreakable(false);tool.setItemMeta(meta);
                    check(!tool.getItemMeta().hasItemFlag(ItemFlag.HIDE_ENCHANTS),"clear flag");
                    stack.setAmount(0);var empty=stack.clone();
                    check(stack.equals(empty) && empty.equals(stack) && stack.isSimilar(stack) && stack.hashCode()==empty.hashCode(),"empty identity");
                    stack.setAmount(1);check(stack.getAmount()==1,"detached amount restoration");
                }
                case "views" -> {
                    var world=Bukkit.getWorlds().getFirst();var chunk=world.getChunkAt(0,0);
                    check(chunk.equals(world.getChunkAt(0,0)),"chunk equality");
                    check(world.getLocationAtKey(0L).getWorld()==world,"world identity");
                    var block=world.getBlockAt(2,201,2);
                    check(block.getState().equals(block.getState()),"state identity");
                    var player=Bukkit.getOfflinePlayer(new UUID(1L,9L));
                    check(player.equals(Bukkit.getOfflinePlayer(player.getUniqueId())),"offline identity");
                    check(Bukkit.getWorlds().getFirst().getWorldFolder().isDirectory(),"world path");
                    check(Bukkit.createPlayerProfile(player.getUniqueId(),"ViewQA").equals(Bukkit.createPlayerProfile(player.getUniqueId(),"ViewQA")),"profile identity");
                    check(Registry.DAMAGE_TYPE.getOrThrow(NamespacedKey.minecraft("generic")).getExhaustion()>=0,"damage type");
                }
                case "keep","drop" -> {
                    keep=name.equals("keep");active=true;
                    try{UnityOnly.life(keep);}finally{active=false;}
                }
                case "targets" -> UnityOnly.target();
                case "placement" -> Placement71.verify();
                case "edit" -> BukkitEdit.verify();
                default -> throw new IllegalArgumentException(name);
            }
            getLogger().info("B71_OK "+name);
        }catch(Throwable ex){getLogger().log(java.util.logging.Level.SEVERE,"B71_FAILED "+name,ex);}
        return true;
    }

    private static final class UnityOnly {
        static void target(){
            var level=mc.unity.adapter.forge.GameEvents.server().overworld();
            var zombie=new net.minecraft.world.entity.monster.zombie.Zombie(net.minecraft.world.entity.EntityTypes.ZOMBIE,level);
            var target=new net.minecraft.world.entity.monster.zombie.Zombie(net.minecraft.world.entity.EntityTypes.ZOMBIE,level);
            zombie.setTarget(target);check(zombie.getTarget()==null,"target cancel");
        }
        static void life(boolean keep){
            var game=mc.unity.adapter.forge.GameEvents.server();var level=game.overworld();
            var plugin=mc.unity.runtime.ServerHooks.pluginHost();
            var p=new net.minecraft.server.level.ServerPlayer(game,level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"CheckKeep"),net.minecraft.server.level.ClientInformation.createDefault());
            var start=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD,7);
            p.getInventory().setItem(0,start);p.setPos(6.5,201,6.5);
            check(level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY)!=keep,"wrong initial gamerule");
            check(!plugin.playerDying(p,p.damageSources().generic()),"unexpected cancellation");
            check(plugin.deathEquipment(p),"equipment event");
            check(p.getInventory().getItem(0).getCount()==(keep?7:0),"inventory mismatch");
            var box=new net.minecraft.world.phys.AABB(3,198,3,9,205,9);
            int count=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,box).stream()
                .filter(drop->drop.getItem().is(net.minecraft.world.item.Items.EMERALD)).mapToInt(drop->drop.getItem().getCount()).sum();
            check(count==(keep?0:7),"ground count "+count);
            var old=mc.unity.core.Attachments.find((mc.unity.core.Attachments.Owner)p,mc.unity.core.PluginData.KEY);
            check(old==null || !old.contains("unity:death_state"),"public PDC leaked");
        }
    }
}
