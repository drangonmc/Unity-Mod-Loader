package org.bukkit.craftbukkit.entity;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.entity.Player;
import org.bukkit.permissions.*;
import org.bukkit.plugin.Plugin;
import java.util.Set;

/** An actual per-connection permissible holder; permission providers can replace the live base. */
public abstract class CraftHumanEntity extends CraftEntity implements org.bukkit.entity.HumanEntity {
    protected final Player view;
    private java.util.function.Supplier<ServerPlayer> handle;
    private final java.util.UUID identity;
    protected PermissibleBase perm;
    protected CraftHumanEntity(Player view,ServerPlayer initial) {
        this.view=view;this.identity=initial.getUUID();
        this.handle=sessionHandle(initial);this.perm=new PermissibleBase(this);
    }
    public static java.util.function.Supplier<ServerPlayer> sessionHandle(ServerPlayer initial){
        return new SessionHandle(initial);
    }
    private static final class SessionHandle implements java.util.function.Supplier<ServerPlayer>{
        private ServerPlayer unbound;
        private net.minecraft.server.network.ServerGamePacketListenerImpl connection;
        SessionHandle(ServerPlayer initial){unbound=initial;}
        public synchronized ServerPlayer get(){
            if(connection==null && unbound.connection!=null){connection=unbound.connection;unbound=null;}
            return connection==null?unbound:connection.getPlayer();
        }
    }
    public void unityBindHandle(java.util.function.Supplier<ServerPlayer> session){handle=session;}
    public ServerPlayer getHandle(){return handle.get();}
    public boolean isOp(){return view.isOp();}
    public boolean hasPermission(String n){return perm.hasPermission(n);}
    public boolean hasPermission(Permission n){return perm.hasPermission(n);}
    public boolean isPermissionSet(String n){return perm.isPermissionSet(n);}
    public boolean isPermissionSet(Permission n){return perm.isPermissionSet(n);}
    public void recalculatePermissions(){perm.recalculatePermissions();}
    public PermissionAttachment addAttachment(Plugin p){return perm.addAttachment(p);}
    public PermissionAttachment addAttachment(Plugin p,int ticks){return perm.addAttachment(p,ticks);}
    public PermissionAttachment addAttachment(Plugin p,String n,boolean v){return perm.addAttachment(p,n,v);}
    public PermissionAttachment addAttachment(Plugin p,String n,boolean v,int ticks){return perm.addAttachment(p,n,v,ticks);}
    public void removeAttachment(PermissionAttachment a){perm.removeAttachment(a);}
    public Set<PermissionAttachmentInfo> getEffectivePermissions(){return perm.getEffectivePermissions();}
    public void clearSessionPermissions(){perm.clearPermissions();}
    @Override public int hashCode(){return identity.hashCode();}
    @Override public boolean equals(Object other){return this==other || other instanceof org.bukkit.OfflinePlayer p && identity.equals(p.getUniqueId());}
    @Override public String toString(){return view.toString();}
    public static Player create(Player delegate,ServerPlayer player) {
        try{return (Player)Class.forName("org.bukkit.craftbukkit.entity.CraftPlayer",true,CraftHumanEntity.class.getClassLoader())
            .getConstructor(Player.class,ServerPlayer.class).newInstance(delegate,player);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Player delegate unavailable",e);}
    }
}
