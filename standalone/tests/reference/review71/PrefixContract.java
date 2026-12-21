package mc.unity.adapter.forge;

import net.neoforged.neoforge.transfer.transaction.*;

/** Isolate the partial-return case without registering a live capability. */
public final class PrefixContract {
    private static final class Stock extends SnapshotJournal<Integer> {
        int count;
        protected Integer createSnapshot(){return count;}
        protected void revertToSnapshot(Integer state){count=state;}
    }
    private static void check(int sign,int capacity,int reported,boolean commit) {
        Stock nativeStock=new Stock();
        int[] calls={0};
        try(var root=Transaction.openRoot()){
            int moved=BulkItemTransfer.settlePrefix(root,64,0,tx->{
                if(Math.abs(nativeStock.count)==capacity)return false;
                nativeStock.updateSnapshots(tx);
                nativeStock.count+=sign;
                return true;
            },prepared->{
                if(prepared!=Math.min(64,capacity) || ++calls[0]!=1)throw new AssertionError(prepared);
                return Math.min(reported,prepared);
            });
            int expected=Math.min(reported,capacity);
            if(moved!=expected || nativeStock.count!=sign*expected)throw new AssertionError("Wrong prepared prefix");
            if(commit)root.commit();
        }
        if(calls[0]!=(capacity==0?0:1) || nativeStock.count!=(commit?sign*Math.min(reported,capacity):0))
            throw new AssertionError("Unbalanced settlement");
    }
    public static void main(String[] args){
        int tests=0;
        for(int sign:new int[]{-1,1})for(int capacity:new int[]{0,7,64})
            for(int actual:new int[]{0,1,7,31,63,64})for(boolean commit:new boolean[]{false,true}){
                check(sign,capacity,actual,commit);tests++;
            }
        System.out.println("PASS prefix cases="+tests);
    }
}
