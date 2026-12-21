package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;

/** Minecraft 26.2 sign editing and signal strength changes. */
final class SignPowerPatches {
    private static final String LEVEL="Lnet/minecraft/world/level/Level;";
    private static final String POS="Lnet/minecraft/core/BlockPos;";
    private static final String PLAYER="Lnet/minecraft/world/entity/player/Player;";
    private static final String STATE="Lnet/minecraft/world/level/block/state/BlockState;";
    private static final String BLOCK="net/minecraft/world/level/block/";
    private static final String SIGN=BLOCK+"entity/SignBlockEntity";
    private static final String WIRE="net/minecraft/world/level/redstone/";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.SignPowerHooks");

    static void add(TransformPlan plan) {
        BukkitPatches.method(plan,SIGN,"updateSignText","validated sign update",(code,e)->{
            if(!(e instanceof InvokeInstruction call && call.owner().asInternalName().equals(SIGN)
                    && call.name().equalsString("updateText") && call.type().equalsString("(Ljava/util/function/UnaryOperator;Z)Z")))return false;
            code.aload(1).invokestatic(HOOK,"sign",mt("(L"+SIGN+";Ljava/util/function/UnaryOperator;Z"+PLAYER+")Z"));
            return true;
        });
        BukkitPatches.method(plan,WIRE+"DefaultRedstoneWireEvaluator","updatePowerStrength","target signal",(code,e)->{
            if(!(e instanceof InvokeInstruction call && call.name().equalsString("calculateTargetStrength")
                    && call.type().equalsString("("+LEVEL+POS+")I")))return false;
            code.with(e).aload(1).aload(2).aload(3).invokestatic(HOOK,"wire",mt("(I"+LEVEL+POS+STATE+")I"));
            return true;
        });
        BukkitPatches.method(plan,BLOCK+"BasePressurePlateBlock","checkPressed","plate signal",(code,e)->{
            if(!(e instanceof InvokeInstruction call && call.name().equalsString("getSignalStrength")
                    && call.type().equalsString("("+LEVEL+POS+")I")))return false;
            code.with(e).aload(2).aload(3).iload(5).invokestatic(HOOK,"power",mt("(I"+LEVEL+POS+"I)I"));
            return true;
        });
        binary(plan,"LeverBlock","pull");
        binary(plan,"ButtonBlock","press");
        BukkitPatches.method(plan,BLOCK+"ButtonBlock","checkPressed","arrow or button release",(code,e)->{
            if(!(e instanceof BranchInstruction branch && branch.opcode()==Opcode.IF_ICMPEQ))return false;
            // The compared values are the proposed and old power flags.
            code.aload(2).aload(3).invokestatic(HOOK,"buttonChange",mt("(ZZ"+LEVEL+POS+")Z")).ifeq(branch.target());
            return true;
        });
    }

    private static void binary(TransformPlan plan,String type,String name){
        plan.add(BLOCK+type,TransformPlan.Stage.PLUGIN_API, 10,"Bukkit events",name+" signal",(cf,model)->{
            int[] hits={0};
            byte[] result=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString(name) && m.methodType().equalsString("("+STATE+LEVEL+POS+PLAYER+")V"),
                new CodeTransform(){
                    public void atStart(CodeBuilder code){
                        hits[0]++;
                        var proceed=code.newLabel();
                        code.aload(1).aload(2).aload(3).loadConstant(type.equals("ButtonBlock") ? 1 : 0);
                        code.invokestatic(HOOK,"activate",mt("("+STATE+LEVEL+POS+"Z)Z"))
                            .ifne(proceed).return_().labelBinding(proceed);
                    }
                    public void accept(CodeBuilder code,CodeElement element){code.with(element);}
                }));
            if(hits[0]!=1)throw new IllegalStateException("Invalid "+type+" signal hook count "+hits[0]);
            return result;
        });
    }
    private static MethodTypeDesc mt(String descriptor){return MethodTypeDesc.ofDescriptor(descriptor);}
}
