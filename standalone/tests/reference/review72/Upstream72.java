package qa.review72;
import net.minecraftforge.common.data.SoundDefinition;

import java.util.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.datamaps.DataMapValueMerger;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;

public final class Upstream72 {
    static final class Journal extends SnapshotParticipant<Integer> {
        int value,commits;
        protected Integer createSnapshot(){return value;}
        protected void readSnapshot(Integer previous){value=previous;}
        protected void onFinalCommit(){commits++;}
        void add(Transaction t,int amount){updateSnapshots(t);value+=amount;}
    }
    private static Object json(SoundDefinition sound)throws Exception{
        var method=SoundDefinition.class.getDeclaredMethod("serialize");
        method.setAccessible(true);
        try{return method.invoke(sound);}
        catch(java.lang.reflect.InvocationTargetException ex){
            if(ex.getCause() instanceof RuntimeException failure)throw failure;
            throw ex;
        }
    }
    public static void main(String[] args)throws Exception {
        var sound=SoundDefinition.definition().replace(true).subtitle("qa.sound")
            .with(SoundDefinition.Sound.sound(Identifier.parse("qa:bell"),SoundDefinition.SoundType.SOUND)
                .weight(3).volume(.5f).pitch(1.25f).stream(true).preload(true).attenuationDistance(12));
        System.out.println("CHECK forge sound="+json(sound));
        try{json(SoundDefinition.definition());throw new AssertionError("empty sound");}
        catch(IllegalStateException expected){System.out.println("CHECK forge empty="+expected.getClass().getSimpleName());}
        var list=DataMapValueMerger.<Integer,Object>listMerger().merge(null,null,List.of(1,2),null,List.of(2,3));
        var set=DataMapValueMerger.<Integer,Object>setMerger().merge(null,null,Set.of(1,2),null,Set.of(2,3));
        var map=DataMapValueMerger.<String,Integer,Object>mapMerger().merge(null,null,Map.of("a",1,"b",3),null,Map.of("a",9));
        if(!list.equals(List.of(1,2,2,3))||set.size()!=3||map.get("a")!=9)throw new AssertionError();
        System.out.println("CHECK neo list="+list+" set="+new TreeSet<>(set)+" map="+new TreeMap<>(map));
        System.out.println("CHECK neo fallback="+DataMapValueMerger.<Integer,Object>defaultMerger().merge(null,null,5,null,7));
        var state=new Journal();
        try(var tx=Transaction.openOuter()){
            state.add(tx,10);try(var child=tx.openNested()){state.add(child,12);child.commit();}
        }
        if(state.value!=0 || state.commits!=0)throw new AssertionError("abort");
        try(var tx=Transaction.openOuter()){
            state.add(tx,5);try(var child=tx.openNested()){state.add(child,97);}
            tx.commit();
        }
        if(state.value!=5 || state.commits!=1)throw new AssertionError("commit");
        System.out.println("CHECK fabric journal="+state.value+" commits="+state.commits);
        System.out.println("CHECK fabric units="+FluidConstants.fromBucketFraction(1,3)+"/"+FluidConstants.fromBucketFraction(1,9));
    }
}