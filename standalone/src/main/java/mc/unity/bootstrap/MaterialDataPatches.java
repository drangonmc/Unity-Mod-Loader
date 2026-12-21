package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;

final class MaterialDataPatches {
    static void add(TransformPlan plan) {
        for(boolean waxing:new boolean[]{true,false}){
            String target=waxing?"net/minecraft/world/item/HoneycombItem":"net/minecraft/world/level/block/WeatheringCopper";
            plan.add(target,TransformPlan.Stage.WORLD, 7,"NeoForge block data maps","material transitions",(cf,model)->{
                int[] calls={0};
                var hook=ClassDesc.of("mc.unity.adapter.neoforge.DataMaps");
                var block=ClassDesc.of("net.minecraft.world.level.block.Block");
                byte[] bytes=cf.transformClass(model,(builder,element)->{
                    if(!(element instanceof MethodModel method)){builder.with(element);return;}
                    String name=method.methodName().stringValue();
                    if(!(waxing?name.equals("getWaxed"):name.equals("getPrevious") || name.equals("getNext") || name.equals("getFirst"))){
                        builder.with(element);return;
                    }
                    if(!waxing && name.equals("getFirst") && method.methodTypeSymbol().equals(MethodTypeDesc.of(block,block))){
                        builder.transformMethod(method,MethodTransform.transformingCode(new CodeTransform(){
                            public void atStart(CodeBuilder c){c.aload(0).invokestatic(hook,"firstOxide",MethodTypeDesc.of(block,block)).areturn();}
                            public void accept(CodeBuilder c,CodeElement element){}
                        }));
                        calls[0]++;return;
                    }
                    builder.transformMethod(method,MethodTransform.transformingCode((code,ins)->{
                        if(ins instanceof InvokeInstruction i && i.owner().asInternalName().equals("com/google/common/collect/BiMap") && i.name().equalsString("get")){
                            code.checkcast(block).loadConstant(waxing?0:name.equals("getNext")?1:2)
                                .invokestatic(hook,"materialTransition",MethodTypeDesc.of(block,ClassDesc.of("java.util.Map"),block,ConstantDescs.CD_int));
                            calls[0]++;
                        } else code.with(ins);
                    }));
                });
                if(calls[0]!=(waxing?1:3))throw new IOException("Changed material transition lookup in "+target+" ("+calls[0]+")");
                return bytes;
            });
        }
    }
}
