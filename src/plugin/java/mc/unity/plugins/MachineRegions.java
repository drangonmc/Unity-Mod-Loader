package mc.unity.plugins;

import java.lang.reflect.*;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;

/** A machine needs approval from each installed region manager. Query the live policy at the actual inventory or block. */
final class MachineRegions {
    private interface Rule {
        boolean edit(Player player,Location at,boolean placing)throws ReflectiveOperationException;
        boolean allows(Location at,Player player,OfflinePlayer identity,boolean mining)throws ReflectiveOperationException;}
    private final Host host;
    private final Map<String,Rule> bindings=new HashMap<>();
    private final Set<String> warned=java.util.concurrent.ConcurrentHashMap.newKeySet();
    MachineRegions(Host host){this.host=host;}
    boolean allows(ServerLevel level,BlockPos pos,NameAndId owner,String operation){
        boolean mine=operation.equals("MINE");
        var wg=host.providers.get("WorldGuard");var residence=host.providers.get("Residence");
        var gp=host.providers.get("GriefPrevention");var just=host.providers.get("JustClaim");var lands=host.providers.get("Lands");var dominion=host.providers.get("Dominion");
        if(wg==null && residence==null && gp==null && just==null && lands==null && dominion==null)return true;
        if(owner==null || !level.getServer().isSameThread())return false;
        var online=level.getServer().getPlayerList().getPlayer(owner.id());
        var identity=online==null?host.server.getOfflinePlayer(owner.id()):host.views.player(online);
        Player subject=online==null || online.level()!=level?null:host.views.player(online);
        if(subject==null && (residence!=null || dominion!=null)){
            String name=owner.name()!=null?owner.name():identity.getName();
            if(name==null || name.isBlank())return false;
            var fake=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(owner.id(),name));
            subject=host.views.player(fake);
        }
        var at=new Location(host.views.world(level),pos.getX(),pos.getY(),pos.getZ());
        boolean worldGuard=evaluate(wg,at,subject,identity,mine);
        boolean res=evaluate(residence,at,subject,identity,mine);
        boolean grief=evaluate(gp,at,subject,identity,mine);
        boolean claims=evaluate(just,at,subject,identity,mine);
        boolean land=evaluate(lands,at,subject,identity,mine);
        boolean dom=evaluate(dominion,at,subject,identity,mine);
        if(Boolean.getBoolean("mc.unity.machineQA"))Host.LOG.info("U33 POLICY "+operation+" "+pos.toShortString()+" "+owner.id()+" WorldGuard="+worldGuard+" Residence="+res+" GriefPrevention="+grief+" JustClaim="+claims+" Lands="+land+" Dominion="+dom);
        return worldGuard && res && grief && claims && land && dom;
    }
    private boolean evaluate(PluginFile.Loader loader,Location at,Player player,OfflinePlayer owner,boolean mine){
        if(loader==null)return true;
        Plugin plugin=loader.plugin;
        if(plugin==null || !plugin.isEnabled())return false;
        String name=plugin.getName();
        try{
            var r=binding(plugin);
            return r.allows(at,player,owner,mine);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            Throwable cause=failure instanceof InvocationTargetException ex?ex.getCause():failure;
            if(cause instanceof VirtualMachineError fatal)throw fatal;
            if(cause instanceof ThreadDeath death)throw death;
            if(warned.add(name))Host.LOG.log(Level.SEVERE,"Machine access denied: "+name+" region query failed",cause);
            return false;
        }
    }
    private synchronized Rule binding(Plugin plugin)throws ReflectiveOperationException {
        String name=plugin.getName();
        Rule rule=bindings.get(name);
        if(rule==null){
            rule=switch(name.toLowerCase(Locale.ROOT)){
                case "worldguard" -> new Guard(plugin);
                case "residence" -> new Residence(plugin);
                case "griefprevention" -> new Grief(plugin);
                case "justclaim" -> new Just(plugin);
                case "lands" -> new Lands(plugin);
                case "dominion" -> new DominionRule(plugin);
                default -> throw new IllegalArgumentException("Unknown region provider "+name);
            };
            bindings.put(name,rule);
        }
        return rule;
    }
    synchronized void close(){bindings.clear();warned.clear();}
    private static final boolean ALLOW_SYSTEM_EDITS=Boolean.getBoolean("mc.unity.allowSystemEdits");
    boolean allowsEdit(UUID actor,Location at,boolean placing) {
        var wg=active("WorldGuard");var res=active("Residence");
        var gp=active("GriefPrevention");var just=active("JustClaim");var lands=active("Lands");var dominion=active("Dominion");
        if(wg==null && res==null && gp==null && just==null && lands==null && dominion==null)return true;
        if(actor==null && ALLOW_SYSTEM_EDITS)return true;
        var player=actor==null?null:host.server.getPlayer(actor);
        if(actor!=null && player==null)return false;
        return editCheck(wg,player,at,placing) && editCheck(res,player,at,placing) && editCheck(gp,player,at,placing) && editCheck(just,player,at,placing) && editCheck(lands,player,at,placing) && editCheck(dominion,player,at,placing);
    }
    private Plugin active(String name){
        var loader=host.providers.get(name);
        return loader!=null && loader.plugin!=null && loader.plugin.isEnabled()?loader.plugin:null;
    }
    private boolean editCheck(Plugin plugin,Player player,Location at,boolean placing){
        if(plugin==null)return true;
        try{
            var rule=binding(plugin);
            return rule.edit(player,at,placing);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            Throwable cause=failure instanceof InvocationTargetException ex?ex.getCause():failure;
            if(cause instanceof VirtualMachineError fatal)throw fatal;
            if(cause instanceof ThreadDeath fatal)throw fatal;
            if(warned.add("edit/"+plugin.getName()))Host.LOG.log(Level.WARNING,"WorldEdit denied a write because "+plugin.getName()+" could not evaluate its region rule",cause);
            return false;
        }
    }
    synchronized void disabled(Plugin plugin){bindings.remove(plugin.getName());warned.remove(plugin.getName());warned.remove("edit/"+plugin.getName());}
    /** LandsAPI 7.25.4. Query LandWorld so sub-areas and wilderness use the provider's own policy. */
    private static final class DominionRule implements Rule {
        final Object api,place,remove,container;
        final Method claim,check;
        DominionRule(Plugin plugin)throws ReflectiveOperationException{
            var cl=plugin.getClass().getClassLoader();
            var cls=cl.loadClass("cn.lunadeer.dominion.api.DominionAPI");api=Objects.requireNonNull(cls.getMethod("getInstance").invoke(null));
            var flags=cl.loadClass("cn.lunadeer.dominion.api.dtos.flag.Flags");var flag=cl.loadClass("cn.lunadeer.dominion.api.dtos.flag.PriFlag");
            claim=cls.getMethod("getDominion",Location.class);check=cls.getMethod("checkPrivilegeFlagSilence",Location.class,flag,Player.class);
            place=flags.getField("PLACE").get(null);remove=flags.getField("BREAK_BLOCK").get(null);container=flags.getField("CONTAINER").get(null);
        }
        public boolean edit(Player p,Location at,boolean placing)throws ReflectiveOperationException{
            if(p==null)return claim.invoke(api,at)==null;
            if(!at.getBlock().getType().isAir() && !(boolean)check.invoke(api,at,remove,p))return false;
            return !placing || (boolean)check.invoke(api,at,place,p);
        }
        public boolean allows(Location at,Player p,OfflinePlayer owner,boolean mining)throws ReflectiveOperationException{
            return p!=null && (boolean)check.invoke(api,at,mining?remove:container,p);
        }
    }
    private static final class Lands implements Rule {
        private final Object api, destroy, place, container;
        private final Method world, online, offline;
        Lands(Plugin plugin)throws ReflectiveOperationException {
            var cl=plugin.getClass().getClassLoader();
            var integration=cl.loadClass("me.angeschossen.lands.api.LandsIntegration");
            var flags=cl.loadClass("me.angeschossen.lands.api.flags.type.Flags");
            var role=cl.loadClass("me.angeschossen.lands.api.flags.type.RoleFlag");
            api=integration.getMethod("of",Plugin.class).invoke(null,plugin);
            world=integration.getMethod("getWorld",World.class);
            var landWorld=world.getReturnType();
            online=landWorld.getMethod("hasRoleFlag",Player.class,Location.class,role,Material.class,boolean.class);
            offline=landWorld.getMethod("hasRoleFlag",UUID.class,Location.class,role);
            destroy=Objects.requireNonNull(flags.getField("BLOCK_BREAK").get(null));
            place=Objects.requireNonNull(flags.getField("BLOCK_PLACE").get(null));
            container=Objects.requireNonNull(flags.getField("INTERACT_CONTAINER").get(null));
        }
        public boolean edit(Player player,Location at,boolean placing)throws ReflectiveOperationException {
            var settings=world.invoke(api,at.getWorld());
            if(settings==null)return true;
            if(player==null)return false;
            var material=at.getBlock().getType();
            if(!material.isAir() && !(boolean)online.invoke(settings,player,at,destroy,material,false))return false;
            return !placing || (boolean)online.invoke(settings,player,at,place,null,false);
        }
        public boolean allows(Location at,Player player,OfflinePlayer owner,boolean mining)throws ReflectiveOperationException {
            var settings=world.invoke(api,at.getWorld());
            if(settings==null)return true;
            var flag=mining?destroy:container;
            return player==null || !(owner instanceof Player) ? (boolean)offline.invoke(settings,owner.getUniqueId(),at,flag)
                : (boolean)online.invoke(settings,player,at,flag,at.getBlock().getType(),false);
        }
    }
    private static final class Grief implements Rule {
        private final Plugin plugin;private final Field store;
        private final Method enabled,lookup,online,offline;
        private final Object build,inventory;
        Grief(Plugin p)throws ReflectiveOperationException{
            plugin=p;var type=p.getClass();var cl=type.getClassLoader();
            var claim=cl.loadClass("me.ryanhamshire.GriefPrevention.Claim");
            var permission=cl.loadClass("me.ryanhamshire.GriefPrevention.ClaimPermission");
            enabled=type.getMethod("claimsEnabledForWorld",World.class);
            store=type.getField("dataStore");lookup=store.getType().getMethod("getClaimAt",Location.class,boolean.class,claim);
            online=claim.getMethod("checkPermission",Player.class,permission,org.bukkit.event.Event.class);
            offline=claim.getMethod("checkPermission",UUID.class,permission,org.bukkit.event.Event.class);
            build=permission.getField("Build").get(null);inventory=permission.getField("Inventory").get(null);
        }
        private boolean test(Location at,Player player,UUID id,Object permission)throws ReflectiveOperationException{
            if(!(boolean)enabled.invoke(plugin,at.getWorld()))return true;
            var claim=lookup.invoke(store.get(plugin),at,false,null);
            if(claim==null)return true;
            if(player!=null)return online.invoke(claim,player,permission,null)==null;
            return id!=null && offline.invoke(claim,id,permission,null)==null;
        }
        public boolean edit(Player p,Location at,boolean placing)throws ReflectiveOperationException{return test(at,p,null,build);}
        public boolean allows(Location at,Player p,OfflinePlayer owner,boolean mine)throws ReflectiveOperationException{return test(at,p,owner.getUniqueId(),mine?build:inventory);}
    }
    private static final class Just implements Rule {
        private final Object manager,build,destroy,containers;
        private final Method lookup,online,offline;
        Just(Plugin p)throws ReflectiveOperationException{
            var get=p.getClass().getMethod("getClaimManager");manager=get.invoke(p);
            var cl=p.getClass().getClassLoader();var flag=cl.loadClass("com.simpleclaims.paper.claim.ClaimFlag");
            lookup=get.getReturnType().getMethod("getClaimAt",Location.class);
            online=get.getReturnType().getMethod("canPerform",Player.class,lookup.getReturnType(),flag);
            offline=lookup.getReturnType().getMethod("canPerform",UUID.class,flag);
            build=flag.getField("BUILD").get(null);destroy=flag.getField("BREAK").get(null);containers=flag.getField("CONTAINERS").get(null);
        }
        private boolean test(Object claim,Player p,UUID id,Object flag)throws ReflectiveOperationException{
            if(claim==null)return true;
            return p!=null?(boolean)online.invoke(manager,p,claim,flag):id!=null && (boolean)offline.invoke(claim,id,flag);
        }
        public boolean edit(Player p,Location at,boolean placing)throws ReflectiveOperationException{
            var claim=lookup.invoke(manager,at);if(claim==null)return true;
            return (at.getBlock().getType().isAir() || test(claim,p,null,destroy)) && (!placing || test(claim,p,null,build));
        }
        public boolean allows(Location at,Player p,OfflinePlayer owner,boolean mine)throws ReflectiveOperationException{
            return test(lookup.invoke(manager,at),p,owner.getUniqueId(),mine?destroy:containers);
        }
    }
    private static final class Guard implements Rule {
        private final Plugin plugin;
        private final Object query,sessions,breakFlag,chestFlag,placeFlag,nonMember;
        private final Method adaptLoc,adaptWorld,wrap,wrapOffline,test,bypass;
        private final Class<?> flag;
        Guard(Plugin p)throws ReflectiveOperationException{
            plugin=p;var cl=p.getClass().getClassLoader();var wg=cl.loadClass("com.sk89q.worldguard.WorldGuard");
            var platformClass=cl.loadClass("com.sk89q.worldguard.internal.platform.WorldGuardPlatform");
            var platform=wg.getMethod("getPlatform").invoke(wg.getMethod("getInstance").invoke(null));
            var local=cl.loadClass("com.sk89q.worldguard.LocalPlayer");
            var world=cl.loadClass("com.sk89q.worldedit.world.World");
            var loc=cl.loadClass("com.sk89q.worldedit.util.Location");
            var adapter=cl.loadClass("com.sk89q.worldedit.bukkit.BukkitAdapter");
            adaptLoc=adapter.getMethod("adapt",Location.class);adaptWorld=adapter.getMethod("adapt",org.bukkit.World.class);
            wrap=p.getClass().getMethod("wrapPlayer",Player.class);wrapOffline=p.getClass().getMethod("wrapOfflinePlayer",OfflinePlayer.class);
            sessions=platformClass.getMethod("getSessionManager").invoke(platform);
            bypass=cl.loadClass("com.sk89q.worldguard.session.SessionManager").getMethod("hasBypass",local,world);
            var regions=platformClass.getMethod("getRegionContainer").invoke(platform);
            query=cl.loadClass("com.sk89q.worldguard.protection.regions.RegionContainer").getMethod("createQuery").invoke(regions);
            flag=cl.loadClass("com.sk89q.worldguard.protection.flags.StateFlag");
            var flags=cl.loadClass("com.sk89q.worldguard.protection.flags.Flags");
            breakFlag=flags.getField("BLOCK_BREAK").get(null);chestFlag=flags.getField("CHEST_ACCESS").get(null);placeFlag=flags.getField("BLOCK_PLACE").get(null);
            var association=cl.loadClass("com.sk89q.worldguard.domains.Association");
            nonMember=cl.loadClass("com.sk89q.worldguard.protection.association.Associables").getMethod("constant",association)
                .invoke(null,association.getField("NON_MEMBER").get(null));
            test=cl.loadClass("com.sk89q.worldguard.protection.regions.RegionQuery").getMethod("testBuild",loc,cl.loadClass("com.sk89q.worldguard.protection.association.RegionAssociable"),flag.arrayType());
        }
        public boolean edit(Player player,Location at,boolean placing)throws ReflectiveOperationException {
            var subject=player==null?nonMember:wrap.invoke(plugin,player);
            if(player!=null && (boolean)bypass.invoke(sessions,subject,adaptWorld.invoke(null,at.getWorld())))return true;
            var location=adaptLoc.invoke(null,at);
            boolean removing=!at.getBlock().getType().isAir();
            if(removing && !testFlag(location,subject,breakFlag))return false;
            return !placing || testFlag(location,subject,placeFlag);
        }
        private boolean testFlag(Object location,Object player,Object selected)throws ReflectiveOperationException{
            var flags=Array.newInstance(flag,1);Array.set(flags,0,selected);
            return (boolean)test.invoke(query,location,player,flags);
        }
        public boolean allows(Location at,Player player,OfflinePlayer owner,boolean mine)throws ReflectiveOperationException{
            var subject=owner instanceof Player live?wrap.invoke(plugin,live):wrapOffline.invoke(plugin,owner);
            if(owner instanceof Player && (boolean)bypass.invoke(sessions,subject,adaptWorld.invoke(null,at.getWorld())))return true;
            Object flags=Array.newInstance(flag,1);Array.set(flags,0,mine?breakFlag:chestFlag);
            return (boolean)test.invoke(query,adaptLoc.invoke(null,at),subject,flags);
        }
    }
    private static final class Residence implements Rule {
        private final Plugin plugin;private final Method canBreak,canPlace,manager,claim,permissions,has,admin,disabled,enabled;private final Object container,use;
        Residence(Plugin p)throws ReflectiveOperationException{
            plugin=p;var cl=p.getClass().getClassLoader();var flags=cl.loadClass("com.bekvon.bukkit.residence.containers.Flags");
            container=flags.getField("container").get(null);use=flags.getField("use").get(null);
            enabled=flags.getMethod("isGlobalyEnabled");
            canBreak=cl.loadClass("com.bekvon.bukkit.residence.listeners.ResidenceBlockListener").getMethod("canBreakBlock",Player.class,org.bukkit.block.Block.class,boolean.class);
            canPlace=cl.loadClass("com.bekvon.bukkit.residence.listeners.ResidenceBlockListener").getMethod("canPlaceBlock",Player.class,org.bukkit.block.Block.class,boolean.class);
            manager=p.getClass().getMethod("getResidenceManager");
            claim=manager.getReturnType().getMethod("getByLoc",Location.class);
            permissions=p.getClass().getMethod("getPermsByLocForPlayer",Location.class,Player.class);
            has=cl.loadClass("com.bekvon.bukkit.residence.protection.FlagPermissions").getMethod("playerHas",Player.class,flags,boolean.class);
            admin=p.getClass().getMethod("isResAdminOn",Player.class);
            disabled=p.getClass().getMethod("isDisabledWorldListener",org.bukkit.block.Block.class);
        }
        public boolean edit(Player player,Location at,boolean placing)throws ReflectiveOperationException{
            var block=at.getBlock();
            if((boolean)disabled.invoke(plugin,block))return true;
            if(player==null)return claim.invoke(manager.invoke(plugin),at)==null;
            if(!block.getType().isAir() && !(boolean)canBreak.invoke(null,player,block,false))return false;
            return !placing || (boolean)canPlace.invoke(null,player,block,false);
        }
        public boolean allows(Location at,Player player,OfflinePlayer owner,boolean mine)throws ReflectiveOperationException{
            if(player==null)return false;
            if(mine)return (boolean)canBreak.invoke(null,player,at.getBlock(),false);
            if((boolean)disabled.invoke(plugin,at.getBlock()) || (boolean)admin.invoke(plugin,player) || !(boolean)enabled.invoke(container))return true;
            var perms=permissions.invoke(plugin,at,player);
            return (boolean)has.invoke(perms,player,container,(boolean)has.invoke(perms,player,use,true));
        }
    }
}
