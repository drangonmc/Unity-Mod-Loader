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
    private static final List<Part> ROOT=List.of(
        new Part(44,50,"extractCameraOverlays"),new Part(50,56,"extractCrosshair"),new Part(56,60,"nextStratum"),
        new Part(60,66,"extractHotbarAndDecorations"),new Part(66,72,"extractEffects"),new Part(72,78,"extractBossOverlay"),
        new Part(78,84,"extractSleepOverlay"),new Part(91,97,"extractDemoOverlay"),new Part(97,103,"extractScoreboardSidebar"),
        new Part(103,109,"extractOverlayMessage"),new Part(109,115,"extractTitle"),new Part(115,121,"extractChat"),
        new Part(121,127,"extractTabList"),new Part(127,166,"extractSubtitleOverlay"),new Part(169,204,"extractSubtitleOverlay"));
    private static final List<Part> HOTBAR=List.of(
        new Part(0,24,"extractHotbar"),new Part(27,33,"extractItemHotbar"),new Part(33,51,"extractPlayerHealth"),
        new Part(51,56,"extractVehicleHealth"),new Part(56,118,"extractBackground"),new Part(118,165,"extractExperienceLevel"),
        new Part(165,182,"extractRenderState"),new Part(182,203,"extractSelectedItemName"),new Part(206,227,"extractAction"));
    static void add(TransformPlan plan){
        plan.add(HUD,82,"Unity HUD","ordered native groups",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(m->m.methodType().equalsString(ARGS+"V")
                && (m.methodName().equalsString("extractRenderState") || m.methodName().equalsString("extractHotbarAndDecorations")),(method,element)->{
                    if(!(element instanceof CodeAttribute code)){method.with(element);return;}
                    boolean bar=code.parent().orElseThrow().methodName().equalsString("extractHotbarAndDecorations");
                    if(code.codeLength()!=(bar?228:205))throw new IllegalStateException("Changed 26.2 HUD control flow");
                    var operations=new TreeMap<Integer,Instruction>();int pc=0;
                    for(var entry:code)if(entry instanceof Instruction op){operations.put(pc,op);pc+=op.sizeInBytes();}
                    var parts=bar?HOTBAR:ROOT;
                    for(var part:parts)if(operations.subMap(part.start,part.end).values().stream().noneMatch(op->op instanceof InvokeInstruction call && call.name().equalsString(part.call)))
                        throw new IllegalStateException("Missing HUD draw anchor "+part.call);
                    hits[0]++;
                    method.withCode(b->{
                        // The contextual bar stores its current selection in local 3.
                        b.allocateLocal(TypeKind.REFERENCE);
                        int frame=b.allocateLocal(TypeKind.REFERENCE);
                        Label next=b.newLabel(),dispatch=b.newLabel(),done=b.newLabel();
                        if(!bar)section(b,code,operations,0,37,dispatch);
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
                                var pred=operations.subMap(0,13);for(var op:pred.values())b.with(op);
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
