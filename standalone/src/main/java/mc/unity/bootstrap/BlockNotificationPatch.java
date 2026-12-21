/* Portions copyright Forge Development LLC and NeoForged contributors. SPDX-License-Identifier: LGPL-2.1-only */
package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

/** Expose the original post-write half of Level.setBlock as the platform method.
 * Copy the actual vanilla calls rather than emulating their flags in a second implementation. */
final class BlockNotificationPatch {
    private static final ClassDesc LEVEL=ClassDesc.of("net.minecraft.world.level.Level");
    private static final ClassDesc POS=ClassDesc.of("net.minecraft.core.BlockPos");
    private static final ClassDesc CHUNK=ClassDesc.of("net.minecraft.world.level.chunk.LevelChunk");
    private static final ClassDesc STATE=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
    private static final ClassDesc BLOCK=ClassDesc.of("net.minecraft.world.level.block.Block");
    private static final MethodTypeDesc WRITE=MethodTypeDesc.of(CD_boolean,POS,STATE,CD_int,CD_int);
    private static final MethodTypeDesc NOTIFY=MethodTypeDesc.of(CD_void,POS,CHUNK,STATE,STATE,CD_int,CD_int);
    private static final String NAME="markAndNotifyBlock";
    static void add(TransformPlan plan){
        plan.add("net/minecraft/world/level/Level",TransformPlan.Stage.GAMEPLAY,4,
            "Block state notifications",NAME,BlockNotificationPatch::split);
    }
    private static int call(List<Instruction> ops,String name)throws IOException{
        int found=-1;
        for(int i=0;i<ops.size();i++)if(ops.get(i) instanceof InvokeInstruction ins && ins.name().equalsString(name)){
            if(found>=0)throw new IOException("Multiple block update anchors "+name);
            found=i;
        }
        if(found<0)throw new IOException("Missing block update anchor "+name);
        return found;
    }
    private static int store(List<Instruction> ops,int i)throws IOException{
        if(i>=ops.size() || !(ops.get(i) instanceof StoreInstruction st) || st.typeKind()!=TypeKind.REFERENCE)
            throw new IOException("Unexpected block write value");
        return st.slot();
    }
    private static byte[] split(ClassFile cf,ClassModel model)throws IOException{
        var original=model.methods().stream().filter(m->m.methodName().equalsString("setBlock") &&
            m.methodTypeSymbol().equals(WRITE)).findFirst().orElseThrow();
        var body=original.code().orElseThrow();
        var elements=body.elementList();
        var ops=elements.stream().filter(Instruction.class::isInstance).map(Instruction.class::cast).toList();
        int chunk=store(ops,call(ops,"getChunkAt")+1);
        int proposed=java.util.stream.IntStream.range(0,ops.size()-1)
            .filter(i->ops.get(i) instanceof InvokeInstruction call && call.name().equalsString("getBlock")
                && ops.get(i+1) instanceof StoreInstruction).findFirst().orElseThrow();
        int block=store(ops,proposed+1);
        int write=call(ops,"setBlockState"), poi=call(ops,"updatePOIOnBlockStateChange");
        int old=store(ops,write+1),now=store(ops,call(ops,"getBlockState")+1);
        if(!body.exceptionHandlers().isEmpty() || ops.get(write+3).opcode()!=Opcode.IFNULL ||
           ops.get(poi+1).opcode()!=Opcode.ICONST_1 || ops.get(poi+2).opcode()!=Opcode.IRETURN)
            throw new IOException("Unexpected Level.setBlock success boundary");
        int begin=elements.indexOf(ops.get(write+3))+1;
        int stop=elements.indexOf(ops.get(poi))+1;
        while(stop<elements.size() && !(elements.get(stop) instanceof Instruction))stop++;
        final int end=stop;
        if(begin<=0 || end<=begin)throw new IOException("Missing setBlock instruction boundary");
        var slots=new HashMap<Integer,Integer>();
        slots.put(0,0);slots.put(1,1);slots.put(2,4);slots.put(3,5);slots.put(4,6);
        slots.put(chunk,2);slots.put(old,3);slots.put(block,7);slots.put(now,8);
        if(slots.size()!=9)throw new IOException("Aliased setBlock locals");
        return cf.transformClass(model,(builder,element)->{
            if(element!=original){builder.with(element);return;}
            builder.transformMethod(original,(method,part)->{
                if(!(part instanceof CodeModel)){method.with(part);return;}
                method.withCode(c->{
                    c.aload(1).invokevirtual(POS,"immutable",MethodTypeDesc.of(POS)).astore(1);
                    for(int i=0;i<elements.size();i++){
                        if(i==begin){
                            c.aload(0).aload(1).aload(chunk).aload(old).aload(2).iload(3).iload(4).invokevirtual(LEVEL,NAME,NOTIFY);
                            i=end;
                        }
                        var e=elements.get(i);
                        if(e instanceof Instruction || e instanceof LabelTarget || e instanceof LineNumber)c.with(e);
                    }
                });
            });
            builder.withMethodBody(NAME,NOTIFY,ClassFile.ACC_PUBLIC,c->{
                int proposedBlock=c.allocateLocal(TypeKind.REFERENCE);
                int currentState=c.allocateLocal(TypeKind.REFERENCE);
                slots.put(block,proposedBlock);
                slots.put(now,currentState);
                c.aload(4).invokevirtual(STATE,"getBlock",MethodTypeDesc.of(BLOCK)).astore(proposedBlock);
                var labels=new HashMap<Label,Label>();
                for(int i=begin;i<end;i++){
                    var e=elements.get(i);
                    if(e instanceof LabelTarget t)c.labelBinding(labels.computeIfAbsent(t.label(),unused->c.newLabel()));
                    else if(e instanceof BranchInstruction branch)c.branch(branch.opcode(),labels.computeIfAbsent(branch.target(),unused->c.newLabel()));
                    else if(e instanceof LoadInstruction l)c.loadLocal(l.typeKind(),Objects.requireNonNull(slots.get(l.slot())));
                    else if(e instanceof StoreInstruction s)c.storeLocal(s.typeKind(),slots.computeIfAbsent(s.slot(),unused->c.allocateLocal(s.typeKind())));
                    else if(e instanceof Instruction || e instanceof LineNumber)c.with(e);
                    if(e==ops.get(poi))c.aload(4).aload(0).aload(1).aload(3)
                        .invokevirtual(STATE,"onBlockStateChange",MethodTypeDesc.of(CD_void,ClassDesc.of("net.minecraft.world.level.LevelReader"),POS,STATE));
                }
                c.return_();
            });
        });
    }
}