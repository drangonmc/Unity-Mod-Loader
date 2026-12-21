package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class MiningPatches {
    private static final ClassDesc HOOK = ClassDesc.of("mc.unity.adapter.common.Mining");
    private static final ClassDesc STATE = ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
    private static final ClassDesc POS = ClassDesc.of("net.minecraft.core.BlockPos");
    private static final ClassDesc LEVEL = ClassDesc.of("net.minecraft.world.level.Level");
    private static final ClassDesc STACK = ClassDesc.of("net.minecraft.world.item.ItemStack");
    private static final ClassDesc PLAYER = ClassDesc.of("net.minecraft.world.entity.player.Player");
    private static final ClassDesc SERVER_PLAYER = ClassDesc.of("net.minecraft.server.level.ServerPlayer");
    private static final ClassDesc SERVER_LEVEL = ClassDesc.of("net.minecraft.server.level.ServerLevel");

    private static final ClassDesc HARVEST=ClassDesc.of("mc.unity.adapter.common.Mining$Harvest");
    private static final ClassDesc NEO_STATE=ClassDesc.of("net.neoforged.neoforge.common.extensions.IBlockStateExtension");
    private static final ClassDesc FLUID=ClassDesc.of("net.minecraft.world.level.material.FluidState");
    static void add(TransformPlan plan, boolean client) {
        plan.add("net/minecraft/world/entity/ExperienceOrb", TransformPlan.Stage.EXTENSIONS, 44, "Experience", "mending repair ratio", (cf, model) -> {
            int[] hits = {0};
            byte[] bytes = cf.transformClass(model, ClassTransform.transformingMethodBodies(
                m -> m.methodName().equalsString("repairPlayerItems"), (code, instruction) -> {
                    if (instruction instanceof InvokeInstruction call && call.name().equalsString("modifyDurabilityToRepairFromXp")
                            && call.owner().asInternalName().equals("net/minecraft/world/item/enchantment/EnchantmentHelper")) {
                        int amount = code.allocateLocal(TypeKind.INT);
                        code.istore(amount).dup().invokeinterface(ClassDesc.of("net.neoforged.neoforge.common.extensions.IItemStackExtension"),
                            "getXpRepairRatio", MethodTypeDesc.of(CD_float)).iload(amount).i2f().fmul().f2i();
                        hits[0]++;
                    }
                    code.with(instruction);
                }));
            if (hits[0] != 1) throw new IOException("Changed mending repair call count " + hits[0]);
            return bytes;
        });
        plan.add("net/minecraft/world/item/ItemStack", TransformPlan.Stage.EXTENSIONS, 44, "Durability", "stack-sensitive item methods", (cf, model) -> {
            var item=ClassDesc.of("net.minecraft.world.item.Item");
            var ext=ClassDesc.of("net.neoforged.neoforge.common.extensions.IItemExtension");
            var hooks=ClassDesc.of("mc.unity.adapter.common.ItemDamageExtensions");
            var names=java.util.Map.of("getMaxDamage",1,"getDamageValue",2,"setDamageValue",4,"isDamaged",8);
            int[] hits={0};
            byte[] result=cf.transformClass(model,(out,el)->{
                if (!(el instanceof MethodModel method) || !names.containsKey(method.methodName().stringValue())) {out.with(el);return;}
                int flag=names.get(method.methodName().stringValue());
                var expected=flag==4?MethodTypeDesc.of(CD_void,CD_int):MethodTypeDesc.of(flag==8?CD_boolean:CD_int);
                if (!method.methodTypeSymbol().equals(expected)) {out.with(el);return;}
                hits[0]++;
                out.transformMethod(method,MethodTransform.transformingCode(new CodeTransform() {
                    @Override public void atStart(CodeBuilder code) {
                        var vanilla=code.newLabel();
                        code.aload(0).loadConstant(flag).invokestatic(hooks,"overridesDurability",MethodTypeDesc.of(CD_boolean,STACK,CD_int)).ifeq(vanilla);
                        if(flag==8) {
                            var damageable=code.newLabel();
                            code.aload(0).invokevirtual(STACK,"isDamageableItem",MethodTypeDesc.of(CD_boolean)).ifne(damageable).iconst_0().ireturn().labelBinding(damageable);
                        }
                        code.aload(0).invokevirtual(STACK,"getItem",MethodTypeDesc.of(item)).aload(0);
                        switch(flag) {
                            case 1 -> code.invokeinterface(ext,"getMaxDamage",MethodTypeDesc.of(CD_int,STACK)).ireturn();
                            case 2 -> code.invokeinterface(ext,"getDamage",MethodTypeDesc.of(CD_int,STACK)).ireturn();
                            case 4 -> code.iload(1).invokeinterface(ext,"setDamage",MethodTypeDesc.of(CD_void,STACK,CD_int)).return_();
                            case 8 -> code.invokeinterface(ext,"isDamaged",MethodTypeDesc.of(CD_boolean,STACK)).ireturn();
                        }
                        code.labelBinding(vanilla);
                    }
                    @Override public void accept(CodeBuilder code, CodeElement element) {code.with(element);}
                }));
            });
            if(hits[0]!=4)throw new IOException("Changed ItemStack durability methods: "+hits[0]);
            return result;
        });
        serverThread(plan);
        HarvestPatches.add(plan);
        SurfacePatches.add(plan,client);
        InteractionExtensions62.add(plan);
        String mode = "net/minecraft/server/level/ServerPlayerGameMode";
        ClassDesc manager = ClassDesc.ofInternalName(mode);
        plan.add(mode, TransformPlan.Stage.EXTENSIONS, 44, "Mining", "harvest before removing the block entity", (cf, model) -> {
            int[] hits = new int[7];
            byte[] result = cf.transformClass(model, ClassTransform.transformingMethodBodies(
                m -> m.methodName().equalsString("destroyBlock") && m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,POS)),
                new CodeTransform() {
                    boolean adjusted;
                    int stateSlot = -1, harvestSlot = -1, planSlot = -1;
                    public void accept(CodeBuilder b, CodeElement e) {
                        if (adjusted && e instanceof StoreInstruction store) {
                            if (store.typeKind() != TypeKind.REFERENCE) throw new IllegalStateException("Expected adjusted block state");
                            stateSlot = store.slot();
                            adjusted = false;
                        }
                        if (e instanceof InvokeInstruction call) {
                            if (call.name().equalsString("canBreak") && call.owner().asInternalName().equals("mc/unity/core/Actions")){
                                planSlot=b.allocateLocal(TypeKind.REFERENCE);b.dup().astore(planSlot);
                            }
                            if (call.name().equalsString("blockActionRestricted")) {
                                b.invokestatic(HOOK, "restricted", MethodTypeDesc.of(CD_boolean,PLAYER,LEVEL,POS,ClassDesc.of("net.minecraft.world.level.GameType")));
                                hits[0]++;return;
                            }
                            if (call.name().equalsString("playerWillDestroy") && call.typeSymbol().returnType().equals(STATE)) {
                                adjusted = true;
                                hits[1]++;
                            }
                            if (call.name().equalsString("removeBlock") && call.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,POS,CD_boolean))) {
                                if (stateSlot < 0) throw new IllegalStateException("Missing adjusted block state");
                                harvestSlot = b.allocateLocal(TypeKind.REFERENCE);
                                b.pop2().pop().aload(0).getfield(manager,"player",SERVER_PLAYER).aload(stateSlot)
                                    .aload(0).getfield(manager,"level",SERVER_LEVEL).aload(1)
                                    .invokestatic(HOOK,"prepare",MethodTypeDesc.of(HARVEST,PLAYER,STATE,LEVEL,POS)).astore(harvestSlot);
                                b.aload(stateSlot).aload(0).getfield(manager,"level",SERVER_LEVEL).aload(1)
                                    .aload(0).getfield(manager,"player",SERVER_PLAYER).aload(harvestSlot)
                                    .aload(planSlot).invokestatic(HOOK,"remove",MethodTypeDesc.of(CD_boolean,STATE,LEVEL,POS,PLAYER,HARVEST,ClassDesc.of("mc.unity.core.Actions$Action")));
                                hits[2]++;return;
                            }
                            if (call.owner().asInternalName().equals("net/minecraft/world/level/block/Block") && call.name().equalsString("destroy")) {
                                var block=ClassDesc.of("net.minecraft.world.level.block.Block");
                                b.pop2().pop2().aload(harvestSlot).invokevirtual(HARVEST,"removalState",MethodTypeDesc.of(STATE))
                                    .invokevirtual(STATE,"getBlock",MethodTypeDesc.of(block)).aload(0).getfield(manager,"level",SERVER_LEVEL)
                                    .aload(1).aload(harvestSlot).invokevirtual(HARVEST,"removalState",MethodTypeDesc.of(STATE)).with(e)
                                    .aload(harvestSlot).invokevirtual(HARVEST,"afterDestroy",MethodTypeDesc.of(CD_void));
                                hits[6]++;return;
                            }
                            if (call.owner().asSymbol().equals(STACK) && call.name().equalsString("copy")) {
                                b.pop().aload(harvestSlot).invokevirtual(HARVEST,"tool",MethodTypeDesc.of(STACK));
                                hits[4]++;return;
                            }
                            if (call.owner().asSymbol().equals(STACK) && call.name().equalsString("mineBlock")) {
                                b.pop2().pop2().pop();hits[5]++;return;
                            }
                            if (call.name().equalsString("hasCorrectToolForDrops") && call.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,STATE))) {
                                if (harvestSlot < 0) throw new IllegalStateException("Missing harvest decision");
                                b.pop2().aload(harvestSlot).invokevirtual(HARVEST,"drops",MethodTypeDesc.of(CD_boolean));hits[3]++;return;
                            }
                        }
                        b.with(e);
                    }
                }));
            check(hits);return result;
        });
        plan.add("net/minecraft/world/entity/player/Player",TransformPlan.Stage.EXTENSIONS, 44,"Mining","tool check event",(cf,model)->{
            int[] hits={0};
            byte[] result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("hasCorrectToolForDrops") &&
                m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,STATE)),(b,e)->{
                if (e instanceof ReturnInstruction) {
                    b.aload(0).aload(1).invokestatic(HOOK,"toolCheck",MethodTypeDesc.of(CD_boolean,CD_boolean,PLAYER,STATE));
                    hits[0]++;
                }
                b.with(e);
            }));
            check(hits);return result;
        });
        if (!client) return;
        String target="net/minecraft/client/multiplayer/MultiPlayerGameMode";
        plan.add(target,TransformPlan.Stage.EXTENSIONS, 44,"Mining","client tool veto and progress reset",(cf,model)->{
            int[] hits={0,0,0};
            byte[] destroy=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("destroyBlock"),new CodeTransform(){
                public void atStart(CodeBuilder b){
                    var game=ClassDesc.of("net.minecraft.client.Minecraft");
                    var next=b.newLabel();
                    b.aload(0).getfield(ClassDesc.ofInternalName(target),"minecraft",game)
                        .getfield(game,"player",ClassDesc.of("net.minecraft.client.player.LocalPlayer")).aload(1)
                        .invokestatic(HOOK,"startingBreak",MethodTypeDesc.of(CD_boolean,PLAYER,POS)).ifeq(next).iconst_0().ireturn().labelBinding(next);
                    hits[0]++;
                }
                private boolean captureState, captureFluid;
                private int state=-1,fluid=-1;
                public void accept(CodeBuilder b,CodeElement e){
                    if (e instanceof StoreInstruction store && store.typeKind()==TypeKind.REFERENCE) {
                        if(captureState){state=store.slot();captureState=false;}
                        if(captureFluid){fluid=store.slot();captureFluid=false;}
                    }
                    if (e instanceof InvokeInstruction call) {
                        if(call.name().equalsString("getBlockState")) captureState=true;
                        if(call.name().equalsString("getFluidState")) captureFluid=true;
                        if(call.name().equalsString("setBlock") && call.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,POS,STATE,CD_int))){
                            if(state<0 || fluid<0)throw new IllegalStateException("Missing client break state");
                            var game=ClassDesc.of("net.minecraft.client.Minecraft");
                            var local=ClassDesc.of("net.minecraft.client.player.LocalPlayer");
                            var world=b.allocateLocal(TypeKind.REFERENCE);
                            b.pop2().pop().astore(world).aload(state).aload(world).aload(1)
                                .aload(0).getfield(ClassDesc.ofInternalName(target),"minecraft",game).getfield(game,"player",local)
                                .dup().invokevirtual(PLAYER,"getMainHandItem",MethodTypeDesc.of(STACK))
                                .invokevirtual(STACK,"copy",MethodTypeDesc.of(STACK)).iconst_0().aload(fluid)
                                .invokestatic(HOOK,"removeClient",MethodTypeDesc.of(CD_boolean,STATE,LEVEL,POS,PLAYER,STACK,CD_boolean,FLUID));
                            hits[2]++;return;
                        }
                    }
                    b.with(e);
                }
            }));
            byte[] result=cf.transformClass(cf.parse(destroy),ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("sameDestroyTarget"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.name().equalsString("isSameItemSameComponents") && i.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,STACK,STACK))){
                    int previous=b.allocateLocal(TypeKind.REFERENCE),selected=b.allocateLocal(TypeKind.REFERENCE);
                    b.astore(previous).astore(selected).aload(selected).aload(previous).with(e);
                    b.aload(selected).aload(previous).invokestatic(HOOK,"sameMiningItem",MethodTypeDesc.of(CD_boolean,CD_boolean,STACK,STACK));
                    hits[1]++;
                }else b.with(e);
            }));
            check(hits);return result;
        });
    }
    private static void serverThread(TransformPlan plan){
        plan.add("net/minecraft/server/MinecraftServer",TransformPlan.Stage.EXTENSIONS, 44,"Logical server","server thread group",(cf,model)->{
            int[] hits={0};
            byte[] result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("spin"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(ClassDesc.of("java.lang.Thread")) &&
                    call.name().equalsString("<init>") && call.typeSymbol().equals(MethodTypeDesc.of(CD_void,ClassDesc.of("java.lang.Runnable"),CD_String))){
                    int name=b.allocateLocal(TypeKind.REFERENCE),task=b.allocateLocal(TypeKind.REFERENCE);
                    b.astore(name).astore(task).getstatic(ClassDesc.of("net.neoforged.fml.util.thread.SidedThreadGroups"),"SERVER",ClassDesc.of("net.neoforged.fml.util.thread.SidedThreadGroup"))
                        .aload(task).aload(name).invokespecial(call.owner().asSymbol(),"<init>",MethodTypeDesc.of(CD_void,ClassDesc.of("java.lang.ThreadGroup"),ClassDesc.of("java.lang.Runnable"),CD_String));
                    hits[0]++;
                }else b.with(e);
            }));
            check(hits);return result;
        });
    }
    private static void check(int[] hits) throws IOException {
        for (int count : hits) if (count != 1) throw new IOException("Changed MC 26.2 mining anchors: "+java.util.Arrays.toString(hits));
    }
}
