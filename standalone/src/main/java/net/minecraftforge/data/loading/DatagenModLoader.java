package net.minecraftforge.data.loading;
/** This launcher invokes the game, never FML's generator entry point. */
public final class DatagenModLoader {
    private DatagenModLoader(){}
    public static boolean isRunningDataGen(){
        return net.neoforged.neoforge.data.loading.DatagenModLoader.isRunningDataGen();
    }
}
