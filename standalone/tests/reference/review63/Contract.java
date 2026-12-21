package qa.review63;

import java.util.Map;
import java.util.Set;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class Contract extends JavaPlugin implements Listener {
    private Inventory menu;
    private int commandRuns;
    private boolean opened;
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    @Override public void onEnable(){
        Bukkit.getPluginManager().registerEvents(this,this);
        Bukkit.getScheduler().runTask(this,()->{
            int tick=Bukkit.getCurrentTick();
            Bukkit.getScheduler().runTask(this,()->{
                getLogger().info("U63_TICKS "+tick+" "+Bukkit.getCurrentTick());
                var cmd=new Command("u63dynamic") {
                    public boolean execute(CommandSender sender,String label,String[] args){
                        getLogger().info("U63_DYNAMIC "+(++commandRuns));return true;
                    }
                };
                Bukkit.getCommandMap().register("review63",cmd);
                getLogger().info("U63_REGISTERED");
            });
        });
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try {
            if(args.length==0){
                var holder=new InventoryHolder(){public Inventory getInventory(){return menu;}};
                menu=Bukkit.createInventory(holder,27,"Review drawer");
                check(menu.getHolder()==holder,"created holder");
                check(menu.getLocation()==null,"custom menu location");
                var sound=Sound.ENTITY_PLAYER_LEVELUP;
                check(Sound.valueOf("ENTITY_PLAYER_LEVELUP")==sound && Registry.SOUNDS.get(sound.getKey())==sound,"sound identity");
                check(Material.STONE.isSolid() && Material.STONE.isOccluding() && Material.OAK_PLANKS.isBurnable()
                    && Material.COAL.isFuel() && Material.CHEST.isInteractable() && Material.STONE.getHardness()>0,"block queries");
                var stack=Material.DIAMOND_PICKAXE.asItemType().createItemStack();
                stack.addUnsafeEnchantment(Enchantment.FORTUNE,3);check(stack.getEnchantmentLevel(Enchantment.FORTUNE)==3,"enchant");
                var key=new NamespacedKey(this,"voucher");
                check(stack.editPersistentDataContainer(p->p.set(key,PersistentDataType.INTEGER,23)),"PDC edit");
                check(stack.getPersistentDataContainer().get(key,PersistentDataType.INTEGER)==23,"PDC read");
                stack.setData(DataComponentTypes.MAX_DAMAGE,212);
                stack.setData(DataComponentTypes.DAMAGE,8);
                stack.setData(DataComponentTypes.CUSTOM_NAME,Component.text("Marked"));
                check(stack.hasData(DataComponentTypes.DAMAGE) && stack.getData(DataComponentTypes.DAMAGE)==8 && stack.isDataOverridden(DataComponentTypes.DAMAGE),"component");
                check(stack.getDataTypes().contains(DataComponentTypes.CUSTOM_NAME),"data types");
                var saved=stack.serialize();var read=ItemStack.deserialize(saved);
                check(read.isSimilar(stack) && read.getAmount()==1,"serialize "+saved);
                var copy=stack.clone();copy.unsetData(DataComponentTypes.DAMAGE);copy.resetData(DataComponentTypes.DAMAGE);
                copy.copyDataFrom(stack,k->k==DataComponentTypes.DAMAGE);
                check(stack.matchesWithoutData(copy,Set.of(),false),"component copy");
                stack.setType(Material.IRON_PICKAXE);check(stack.getType()==Material.IRON_PICKAXE,"setType");
                check(Bukkit.dispatchCommand(sender,"u63dynamic"),"dispatch");
                getLogger().info("U63_API_PASS");
            }else if(args[0].equals("double")){
                var p=Bukkit.getPlayerExact("UiWitness");
                var view=p.getOpenInventory();
                check(view.getTopInventory() instanceof DoubleChestInventory,"double chest view");
                var doubleChest=(DoubleChestInventory)view.getTopInventory();
                check(doubleChest.getSize()==54 && doubleChest.getLeftSide().getSize()==27 && doubleChest.getRightSide().getSize()==27,"double size");
                check(doubleChest.getHolder().getLocation()!=null && doubleChest.getHolder().getWorld()==p.getWorld(),"double chest coordinates");
                check(doubleChest.getHolder()!=null && doubleChest.getHolder().getLeftSide() instanceof org.bukkit.block.Chest &&
                    doubleChest.getHolder().getRightSide() instanceof org.bukkit.block.Chest,"double chest owners");
                check(doubleChest.getLeftSide().getLocation().getBlockX()!=doubleChest.getRightSide().getLocation().getBlockX(),"double sides");
                getLogger().info("U63_DOUBLE_PASS");
            }else if(args[0].equals("open")){
                var p=Bukkit.getPlayerExact("UiWitness");
                check(p!=null,"player");p.openInventory(menu);
                var view=p.getOpenInventory();
                check(opened && view.getTitle().equals("Review drawer") && menu.equals(view.getTopInventory()) &&
                    menu.getHolder()==view.getTopInventory().getHolder(),"menu after open");
                check(p.performCommand("u63dynamic"),"performCommand");
                getLogger().info("U63_MENU_PASS");
            }
        } catch(Throwable ex){ getLogger().log(java.util.logging.Level.SEVERE,"U63_FAILED",ex); }
        return true;
    }
    @EventHandler public void complete(com.destroystokyo.paper.event.server.AsyncTabCompleteEvent event){
        if(event.getBuffer().contains("u63client")){
            check(event.isAsynchronous() && !Bukkit.isPrimaryThread(),"wrong suggestion thread");
            event.completions(java.util.List.of(com.destroystokyo.paper.event.server.AsyncTabCompleteEvent.Completion.completion("u63server",Component.text("tip"))));
            event.setHandled(true);
        }
    }
    @EventHandler public void commandTree(com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent<?> event){
        if(event.isAsynchronous()){
            check(!event.hasFiredAsync(),"async tree phase");
            var extra=com.mojang.brigadier.builder.LiteralArgumentBuilder.<io.papermc.paper.command.brigadier.CommandSourceStack>literal("u63tree")
                .requires(source->io.papermc.paper.command.brigadier.CommandSourceStack.class.isInstance(source));
            ((com.mojang.brigadier.tree.RootCommandNode)event.getCommandNode()).addChild(extra.build());
        }else {
            check(event.hasFiredAsync() && event.getCommandNode().getChild("u63tree")!=null,"sync tree phase");
            getLogger().info("U63_TREE_BOTH");
        }
    }
    @EventHandler public void open(InventoryOpenEvent e) {
        if(e.getView().getTitle().equals("Review drawer"))
            opened=e.getInventory().equals(menu) && e.getInventory().getHolder()==menu.getHolder();
    }
}
