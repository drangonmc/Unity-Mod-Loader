package qa.unity52.offline;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import mc.unity.adapter.common.NestedArchives;
import mc.unity.adapter.fabric.FabricApiBundle;
public class Profiles {
    public static void main(String[] args)throws Exception{
        var root=Path.of(args[0]);
        for(String name:List.of("member","legacy","suggests","recommends","nested","higher","light","conflict")){
            var folder=root.resolve(name);
            try(var choice=NestedArchives.resolve(folder,true)){
                boolean full=choice.officialFabricApi(),expected=!Set.of("higher","light").contains(name);
                if(name.equals("conflict") || full!=expected)throw new AssertionError(name+" "+full);
                System.out.println("PASS "+name+" -> "+(full?"full":"light"));
            }catch(java.io.IOException bad){
                if(!name.equals("conflict") || !bad.getMessage().contains("standalone")||!bad.getMessage().contains("fabric-api-base"))throw bad;
                System.out.println("PASS conflict -> "+bad.getMessage());
            }
        }
    }
}
