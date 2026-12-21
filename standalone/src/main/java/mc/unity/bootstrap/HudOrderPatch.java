package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.attribute.CodeAttribute;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

/** Thread the native 26.2 basic blocks through the requested order. Calls remain in their
 * original methods so Fabric and author Mixins can still wrap each real draw operation. */
final class HudOrderPatch {
    private static final String HUD="net/minecraft/client/gui/Hud";
    private static final String ARGS="(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)";
    private static final ClassDesc LAYERS=ClassDesc.of("net.minecraftforge.client.gui.overlay.ForgeLayeredDraw");
    private static final ClassDesc FRAME=ClassDesc.of("net.minecraftforge.client.gui.overlay.ForgeLayeredDraw$Frame");
    private record Part(int start,int end,String call){}
    private static final List<String> ROOT=List.of("extractCameraOverlays","extractCrosshair","nextStratum","extractHotbarAndDecorations",
        "extractEffects","extractBossOverlay","extractSleepOverlay","extractDemoOverlay","extractScoreboardSidebar",
        "extractOverlayMessage","extractTitle","extractChat","extractTabList","extractSubtitleOverlay","extractSubtitleOverlay");
    private static final List<String> HOTBAR=List.of("extractHotbar","extractItemHotbar","extractPlayerHealth","extractVehicleHealth",
        "extractBackground","extractExperienceLevel","extractRenderState","extractSelectedItemName","extractAction");
    private static int branchAfter(NavigableMap<Integer,Instruction> ops,int start,Opcode expected) {
        for(var e:ops.tailMap(start,true).entrySet()) if(e.getValue() instanceof BranchInstruction) {
            if(e.getValue().opcode()==expected)return e.getKey();
            break;
        }
        throw new IllegalStateException("Missing HUD predicate "+expected+" after "+start);
    }
    private static int after(NavigableMap<Integer,Instruction> ops,int key) {
        return Objects.requireNonNull(ops.higherKey(key),"Missing HUD continuation");
    }
    private static int hiddenGuard(NavigableMap<Integer,Instruction> ops,int start) {
        for(var e:ops.tailMap(start,true).entrySet()) {
            if(e.getValue() instanceof FieldInstruction f && f.name().equalsString("isHidden") && f.opcode()==Opcode.GETFIELD)
                return after(ops,branchAfter(ops,e.getKey(),Opcode.IFNE));
            if(e.getValue() instanceof BranchInstruction)break;
        }
        throw new IllegalStateException("Missing vanilla HUD visibility predicate");
    }
    private static List<Part> parts(NavigableMap<Integer,Instruction> ops,boolean bar,int prefixEnd) {
        List<Part> result=new ArrayList<>();
        int start=bar?ops.firstKey():hiddenGuard(ops,prefixEnd);
        for(String anchor:bar?HOTBAR:ROOT){
            if(!bar && anchor.equals("extractDemoOverlay"))start=hiddenGuard(ops,start);
            if(ops.get(start).opcode()==Opcode.GOTO || ops.get(start).opcode()==Opcode.GOTO_W)start=after(ops,start);
            int end=-1;
            for(var e:ops.tailMap(start,true).entrySet()){
                if(e.getValue() instanceof InvokeInstruction call && call.name().equalsString(anchor)) {end=after(ops,e.getKey());break;}
            }
            if(end<0)throw new IllegalStateException("Missing native HUD draw call "+anchor);
            result.add(new Part(start,end,anchor));start=end;
        }
        if(ops.tailMap(start,true).values().stream().anyMatch(op->op.opcode()!=Opcode.RETURN && op.opcode()!=Opcode.NOP))
            throw new IllegalStateException("Unexpected instructions following the last HUD layer");
        return result;
    }
    static void add(TransformPlan plan){
        plan.add(HUD,TransformPlan.Stage.CONTENT, 17,"Unity HUD","ordered native groups",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodType().equalsString(ARGS+"V")
                && (m.methodName().equalsString("extractRenderState") || m.methodName().equalsString("extractHotbarAndDecorations")),(method,element)->{
                    if(!(element instanceof CodeAttribute code)){method.with(element);return;}
                    boolean bar=code.parent().orElseThrow().methodName().equalsString("extractHotbarAndDecorations");
                    var operations=new TreeMap<Integer,Instruction>();int pc=0;
                    for(var entry:code)if(entry instanceof Instruction op){operations.put(pc,op);pc+=op.sizeInBytes();}
                    int prefixEnd=bar?0:after(operations,operations.entrySet().stream().filter(row->row.getValue().opcode()==Opcode.RETURN)
                        .findFirst().orElseThrow().getKey());
                    int spectatorTest=bar?branchAfter(operations,0,Opcode.IF_ACMPNE):0;
                    var parts=parts(operations,bar,prefixEnd);
                    hits[0]++;
                    method.withCode(b->{
                        // The contextual bar stores its current selection in local 3.
                        for(int slot=3;slot<code.maxLocals();slot++)b.allocateLocal(TypeKind.REFERENCE);
                        int frame=b.allocateLocal(TypeKind.REFERENCE);
                        Label next=b.newLabel(),dispatch=b.newLabel(),done=b.newLabel();
                        if(!bar)section(b,code,operations,0,prefixEnd,dispatch);
                        b.labelBinding(dispatch);
                        if(!bar){
                            var allowed=b.newLabel();
                            b.aload(1).aload(2).invokestatic(ClassDesc.of("mc.unity.client.ClientSurface"),"guiPre",MethodTypeDesc.ofDescriptor(ARGS+"Z")).ifeq(allowed).return_().labelBinding(allowed);
                        }
                        b.loadConstant(bar?1:0).invokestatic(LAYERS,"frame",MethodTypeDesc.of(FRAME,ConstantDescs.CD_boolean)).astore(frame)
                            .labelBinding(next).aload(frame).aload(1).aload(2).invokevirtual(FRAME,"next",MethodTypeDesc.ofDescriptor(ARGS+"I"));
                        var cases=new ArrayList<SwitchCase>();for(int i=0;i<parts.size();i++)cases.add(SwitchCase.of(i,b.newLabel()));
                        b.tableswitch(done,cases);
                        for(var branch:cases){
                            int i=branch.caseValue();var part=parts.get(i);b.labelBinding(branch.target());
                            if(bar && (i==1 || i==8)){
                                // The two vanilla spectator branches originally shared their predicates.
                                var pred=operations.subMap(0,spectatorTest);for(var op:pred.values())b.with(op);
                                if(i==1)b.if_acmpeq(next);else b.if_acmpne(next);
                            }
                            section(b,code,operations,part.start,part.end,next);b.goto_(next);
                        }
                        b.labelBinding(done);
                        if(!bar)b.aload(1).aload(2).invokestatic(ClassDesc.of("mc.unity.client.ClientSurface"),"guiPost",MethodTypeDesc.ofDescriptor(ARGS+"V"));
                        b.return_();
                    });
                }));
            if(hits[0]!=2)throw new IOException("Changed HUD method count "+hits[0]);return bytes;
        });
    }
    private static void section(CodeBuilder b,CodeAttribute code,NavigableMap<Integer,Instruction> all,int start,int end,Label exit){
        var labels=new HashMap<Integer,Label>();
        var section=all.subMap(start,true,end,false);
        for(var op:section.values())if(op instanceof BranchInstruction branch){
            int target=code.labelToBci(branch.target());
            if(target>=start && target<end)labels.computeIfAbsent(target,k->b.newLabel());
        }
        for(var row:section.entrySet()){
            var label=labels.get(row.getKey());if(label!=null)b.labelBinding(label);
            if(row.getValue() instanceof BranchInstruction branch)b.branch(branch.opcode(),labels.getOrDefault(code.labelToBci(branch.target()),exit));
            else b.with(row.getValue());
        }
    }
}
