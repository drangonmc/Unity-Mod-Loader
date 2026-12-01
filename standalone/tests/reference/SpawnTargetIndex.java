import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.*;
import java.util.jar.*;
public class SpawnTargetIndex {
    public static void main(String[] args)throws Exception{
        var files=new TreeMap<String,Integer>();try(var z=new JarFile(args[0])){
            for(var e:z.stream().filter(x->x.getName().endsWith(".class")).toList()){
                byte[] bytes;try(var in=z.getInputStream(e)){bytes=in.readAllBytes();}
                if(!new String(bytes,java.nio.charset.StandardCharsets.ISO_8859_1).contains("finalizeSpawn"))continue;
                var model=ClassFile.of().parse(bytes);int hits=0;
                for(var method:model.methods())if(method.code().isPresent())for(var ins:method.code().get())
                    if(ins instanceof InvokeInstruction call && call.opcode()==Opcode.INVOKEVIRTUAL && call.name().equalsString("finalizeSpawn")
                        && call.type().equalsString("(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/SpawnGroupData;)Lnet/minecraft/world/entity/SpawnGroupData;"))hits++;
                if(hits!=0)files.put(model.thisClass().asInternalName(),hits);
            }
        }
        files.forEach((name,hits)->System.out.println(name+" "+hits));
    }
}

