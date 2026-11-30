package net.minecraftforge.fml;
public enum ModLoadingStage {ERROR,VALIDATE,CONSTRUCT,COMMON_SETUP,SIDED_SETUP,ENQUEUE_IMC,PROCESS_IMC,COMPLETE,DONE;
    private final DeferredWorkQueue work=new DeferredWorkQueue();
    public DeferredWorkQueue getDeferredWorkQueue(){return work;}
    public static void clearQueues(){for(var stage:values())stage.work.clear();}
}
