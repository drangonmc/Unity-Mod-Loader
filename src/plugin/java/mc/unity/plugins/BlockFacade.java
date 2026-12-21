package mc.unity.plugins;

import java.lang.invoke.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;

/** Live world coordinates. Snapshot reads are kept separate from this handle. */
public abstract class BlockFacade implements Block {
    private static final MethodHandle CREATE;
    static {
        try {
            var type=Class.forName("org.bukkit.craftbukkit.block.CraftBlock",false,BlockFacade.class.getClassLoader());
            var signature=MethodType.methodType(void.class,BlockViews.class,ServerLevel.class,BlockPos.class);
            CREATE=MethodHandles.publicLookup().findConstructor(type,signature).asType(signature.changeReturnType(Block.class));
        } catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    static Block at(BlockViews owner,ServerLevel world,BlockPos pos){
        try{return (Block)CREATE.invokeExact(owner,world,pos);}
        catch(RuntimeException|Error e){throw e;}
        catch(Throwable e){throw new IllegalStateException(e);}
    }
    private final BlockViews owner;
    private final ServerLevel level;
    private final BlockPos pos;
    protected BlockFacade(BlockViews owner,ServerLevel level,BlockPos pos){
        this.owner=owner;this.level=level;this.pos=pos.immutable();
    }
    public World getWorld(){return owner.views.world(level);}
    public int getX(){return pos.getX();}
    public int getY(){return pos.getY();}
    public int getZ(){return pos.getZ();}
    public Location getLocation(){return new Location(getWorld(),getX(),getY(),getZ());}
    public Location getLocation(Location at){
        if(at==null)return null;
        at.setWorld(getWorld());at.setX(getX());at.setY(getY());at.setZ(getZ());
        at.setPitch(0);at.setYaw(0);return at;
    }
    public Chunk getChunk(){return owner.views.chunk(level,getX()>>4,getZ()>>4);}
    public Block getRelative(int x,int y,int z){return owner.block(level,pos.offset(x,y,z));}
    public Block getRelative(BlockFace face){return getRelative(face,1);}
    public Block getRelative(BlockFace face,int n){return getRelative(face.getModX()*n,face.getModY()*n,face.getModZ()*n);}
    public Material getType(){return BlockViews.material(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()));}
    public byte getLightFromBlocks(){return (byte)level.getBrightness(LightLayer.BLOCK,pos);}
    public byte getLightFromSky(){return (byte)level.getBrightness(LightLayer.SKY,pos);}
    public byte getLightLevel(){return (byte)level.getMaxLocalRawBrightness(pos);}
    public BlockData getBlockData(){return BlockViews.data(level.getBlockState(pos));}
    public BlockState getState(){return owner.snapshot(level,pos,level.getBlockState(pos));}
    public BlockState getState(boolean snapshot){return getState();}
    public boolean isPassable(){return level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();}
    public boolean isEmpty(){return level.getBlockState(pos).isAir();}
    public boolean isLiquid(){return level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.LiquidBlock;}
    public void setType(Material type){setType(type,true);}
    public void setType(Material type,boolean physics){
        var block=BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.Identifier.parse(type.getKey().toString()))
            .orElseThrow(()->new IllegalArgumentException("Not a block "+type));
        write(block.defaultBlockState(),physics);
    }
    public void setBlockData(BlockData data){setBlockData(data,true);}
    public void setBlockData(BlockData data,boolean physics){write(BlockViews.nativeState(level,data),physics);}
    private void write(net.minecraft.world.level.block.state.BlockState state,boolean physics){
        level.setBlock(pos,state,physics?3:net.minecraft.world.level.block.Block.UPDATE_CLIENTS|
            net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE|net.minecraft.world.level.block.Block.UPDATE_SKIP_ON_PLACE);
    }
    public boolean equals(Object o){return o instanceof BlockFacade other && level==other.level && pos.equals(other.pos);}
    public int hashCode(){return 31*System.identityHashCode(level)+pos.hashCode();}
    public String toString(){return pos.toShortString();}
}
