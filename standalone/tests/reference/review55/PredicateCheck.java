package mc.unity.adapter.fabric;

import com.google.gson.JsonParser;
import java.util.jar.JarFile;

/** Independent metadata cases plus the public on-demand assembly path. */
public final class PredicateCheck {
    public static void main(String[] args)throws Exception{
        for(String rule:new String[]{"breaks","conflicts"}){
            for(Object[] row:new Object[][]{
                {"fabric-api","\"<0.100.0\"",false},{"fabric","\">=0.161.0 <0.162.0\"",true},
                {"fabric-api-base","[\"<1.0\",\"=2.0.4\"]",true},{"fabric-api-base","\">=3\"",false},
                {"fabric-transfer-api-v1","\"8.x\"",true},{"unrelated","\"*\"",false}}){
                String json="{\""+rule+"\":{\""+row[0]+"\":"+row[1]+"}}";
                if(FabricApiBundle.conflictsWithBundle(JsonParser.parseString(json).getAsJsonObject())!=(boolean)row[2])throw new AssertionError(json);
            }
        }
        for(int i=0;i<args.length;i++)try(var jar=new JarFile(args[i])){
            if(FabricApiBundle.needs(jar,java.util.Set.of())!=(i==0))throw new AssertionError("bundle choice "+i);
        }
        System.out.println("PASS both keys, umbrella and alias, module versions, wildcard, compound range, alternative ranges; actual bundle selection");
    }
}
