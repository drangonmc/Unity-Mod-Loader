package mc.unity.plugins;

import java.util.function.Supplier;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.block.data.BlockData;

public abstract class BlockDataFacade {
    protected final BlockData view;
    private Supplier<BlockState> current;
    protected BlockDataFacade(BlockData view, BlockState state){this.view=view;current=()->state;}
    public final BlockState getState(){return current.get();}
    public static BlockData create(BlockState state){return BlockViews.data(state);}
    static BlockData wrap(Class<? extends BlockData> type,BlockData view,BlockState state,Supplier<BlockState> current){
        String owner=type==BlockData.class?"org.bukkit.craftbukkit.block.data.CraftBlockData":"org.bukkit.craftbukkit.block.impl.Craft"+type.getSimpleName();
        try{
            var result=(BlockDataFacade)Class.forName(owner,true,BlockDataFacade.class.getClassLoader())
                .getConstructor(BlockData.class,BlockState.class).newInstance(view,state);
            result.current=current;
            return (BlockData)result;
        }catch(ReflectiveOperationException error){throw new IllegalStateException(owner,error);}
    }
    @Override public boolean equals(Object other){return other instanceof BlockDataFacade data && getState()==data.getState();}
    @Override public int hashCode(){return getState().hashCode();}
    @Override public String toString(){return view.getAsString();}
}
