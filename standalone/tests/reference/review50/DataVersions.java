package qa.unity50;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.lang.reflect.Proxy;
import mc.unity.adapter.neoforge.ConditionalData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
public class DataVersions {
    public static void main(String[] args)throws Exception{
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();
        var id=Identifier.parse("test50:recipe/subject.json");
        var pack=(PackResources)Proxy.newProxyInstance(DataVersions.class.getClassLoader(),new Class<?>[]{PackResources.class},(p,m,a)->{
            if(m.getName().equals("packId"))return "test50";throw new UnsupportedOperationException(m.toString());});
        try(var a=new JarFile(args[0]);var b=new JarFile(args[1])){
            ConditionalData.prepare(List.of(a,b));
            for(int i=1;i<=3;i++){
                final String json="{\"revision\":"+i+"}";
                var input=Map.of(id,new Resource(pack,()->new ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
                boolean enabled=ConditionalData.select(input,null).containsKey(id);
                if(enabled!=(i==3))throw new AssertionError("Unexpected enablement for revision "+i+": "+enabled);
            }
        }finally{ConditionalData.clear();}
        System.out.println("PASS both registered source hashes filtered; independent pack override retained");
    }
}
