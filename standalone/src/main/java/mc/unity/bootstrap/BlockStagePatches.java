package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class BlockStagePatches {
    private static final String ROOT="net/minecraft/world/level/";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.BlockStages");
    private static final ClassDesc BATCH=HOOK.nested("Portal");
    private static final ClassDesc LEVEL=ClassDesc.ofInternalName(ROOT+"LevelAccessor");
    private static final ClassDesc SERVER_ACCESS=ClassDesc.ofInternalName(ROOT+"ServerLevelAccessor");
    private static final ClassDesc SERVER=ClassDesc.of("net.minecraft.server.level.ServerLevel");
    private static final ClassDesc POS=ClassDesc.of("net.minecraft.core.BlockPos");
    private static final ClassDesc STATE=ClassDesc.ofInternalName(ROOT+"block/state/BlockState");
    private static final ClassDesc OPTIONAL=ClassDesc.of("java.util.Optional");
    private static MethodTypeDesc type(ClassDesc result,ClassDesc... args){return MethodTypeDesc.of(result,args);}

    static void add(TransformPlan plan) {
        plan.add(ROOT+"redstone/NeighborUpdater",TransformPlan.Stage.CONNECTION, 12,"Bukkit block stages","physics",(cf,model)->{
            int[] hits={0,0};
            var result=cf.transformClass(model,ClassTransform.transformingMethods(
                m->m.methodName().equalsString("executeUpdate") || m.methodName().equalsString("executeShapeUpdate"),
                (method,e)->{
                    if(!(e instanceof CodeModel body)){method.with(e);return;}
                    boolean shape=body.parent().orElseThrow().methodName().equalsString("executeShapeUpdate");
                    method.transformCode(body,new CodeTransform(){
                        public void atStart(CodeBuilder code){
                            hits[shape?0:1]++;
                            var allow=code.newLabel();
                            code.aload(0).aload(2);
                            if(shape)code.aload(3);else code.aconst_null();
                            code.invokestatic(HOOK,"physics",type(CD_boolean,LEVEL,POS,POS)).ifne(allow).return_().labelBinding(allow);
                        }
                        public void accept(CodeBuilder code,CodeElement ins){code.with(ins);}
                    });
                }));
            if(!Arrays.equals(hits,new int[]{1,1}))throw new IOException("Changed neighbor update anchors");
            return result;
        });
        String block=ROOT+"block/";
        growth(plan,block+"CropBlock",2,"randomTick","growCrops");
        growth(plan,block+"StemBlock",3,"randomTick","performBonemeal");
        growth(plan,block+"CactusBlock",2,"randomTick");
        growth(plan,block+"SugarCaneBlock",1,"randomTick");
        growth(plan,block+"NetherWartBlock",1,"randomTick");
        growth(plan,block+"CocoaBlock",2,"randomTick","performBonemeal");
        growth(plan,block+"SweetBerryBushBlock",2,"randomTick","performBonemeal");
        growth(plan,block+"GrowingPlantHeadBlock",2,"randomTick","performBonemeal");
        growth(plan,block+"BuddingAmethystBlock",1,"randomTick");
        growth(plan,block+"MangrovePropaguleBlock",2,"randomTick","performBonemeal");
        growth(plan,block+"FlowerBedBlock",1,"performBonemeal");
        growth(plan,block+"CaveVinesBlock",1,"performBonemeal");
        change(plan,block+"LiquidBlock",2,false,Set.of("shouldSpreadLiquid"));
        change(plan,ROOT+"material/LavaFluid",1,false,Set.of("spreadTo"));
        change(plan,block+"ConcretePowderBlock",1,false,Set.of("onLand"));
        change(plan,"net/minecraft/server/level/ServerLevel",3,false,Set.of("tickPrecipitation"));
        portals(plan,false);
        portals(plan,true);
        plan.add(ROOT+"portal/PortalShape",TransformPlan.Stage.CONNECTION, 12,"Bukkit block stages","portal lighting",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("createPortalBlocks"),new CodeTransform(){
                    int state=-1;
                    public void accept(CodeBuilder code,CodeElement e){
                        code.with(e);
                        if(e instanceof StoreInstruction st && st.typeKind()==TypeKind.REFERENCE)state=st.slot();
                        if(e instanceof InvokeInstruction call && call.name().equalsString("betweenClosed") && state>=0){
                            hits[0]++;
                            var vanilla=code.newLabel();
                            code.dup().aload(1).aload(state).invokestatic(HOOK,"fire",
                                type(CD_boolean,ClassDesc.of("java.lang.Iterable"),LEVEL,STATE))
                                .ifeq(vanilla).pop().return_().labelBinding(vanilla);
                        }
                    }
                }));
            if(hits[0]!=1)throw new IOException("Changed portal lighting anchor");
            return bytes;
        });
    }

    private static void growth(TransformPlan plan,String owner,int count,String... methods){
        change(plan,owner,count,true,Set.of(methods));
    }

    private static void change(TransformPlan plan,String owner,int count,boolean grow,Set<String> names){
        plan.add(owner,TransformPlan.Stage.CONNECTION, 12,"Bukkit block stages",grow?"growth":"formation",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                method->names.contains(method.methodName().stringValue()),CodeTransform.ofStateful(()->new CodeTransform(){
                    int updates;
                    public void accept(CodeBuilder code,CodeElement e) {
                        if(!(e instanceof InvokeInstruction call)){code.with(e);return;}
                        boolean flags=call.name().equalsString("setBlock") && call.typeSymbol().equals(type(CD_boolean,POS,STATE,CD_int));
                        boolean update=call.name().equalsString("setBlockAndUpdate") && call.typeSymbol().equals(type(CD_boolean,POS,STATE));
                        if(!flags && !update){code.with(e);return;}
                        // Internal age resets and the stem attaching to its own fruit aren't new growth.
                        if(flags && (owner.endsWith("/CactusBlock") || owner.endsWith("/SugarCaneBlock")) ||
                           update && owner.endsWith("/StemBlock") && ++updates>1){code.with(e);return;}
                        hits[0]++;
                        int world=code.allocateLocal(TypeKind.REFERENCE),pos=code.allocateLocal(TypeKind.REFERENCE);
                        int state=code.allocateLocal(TypeKind.REFERENCE);
                        int mode=flags ? code.allocateLocal(TypeKind.INT) : -1;
                        if(flags)code.istore(mode);
                        var allowed=code.newLabel();
                        code.astore(state).astore(pos).astore(world).aload(world).aload(pos).aload(state).loadConstant(grow?1:0)
                            .invokestatic(HOOK,"change",type(STATE,LEVEL,POS,STATE,CD_boolean))
                            .astore(state).aload(state).ifnonnull(allowed);
                        if(owner.endsWith("/LiquidBlock"))code.iconst_0().ireturn();else code.return_();
                        code.labelBinding(allowed).aload(world).aload(pos).aload(state);
                        if(flags)code.iload(mode);
                        code.with(call);
                    }
                })));
            if(hits[0]!=count)throw new IOException("Changed "+owner+" mutation count "+hits[0]+"/"+count);
            return bytes;
        });
    }

    private static void portals(TransformPlan plan,boolean end){
        String owner=ROOT+(end?"levelgen/feature/EndPlatformFeature":"portal/PortalForcer");
        plan.add(owner,TransformPlan.Stage.CONNECTION, 12,"Bukkit block stages","defer portal writes",(cf,model)->{
            int[] hits={0,0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString(end?"createEndPlatform":"createPortal"),new CodeTransform(){
                    int batch;
                    public void atStart(CodeBuilder code){
                        batch=code.allocateLocal(TypeKind.REFERENCE);
                        code.aload(0);
                        if(!end)code.getfield(ClassDesc.ofInternalName(owner),"level",SERVER);
                        code.ldc(end?"END_PLATFORM":"NETHER_PAIR").invokestatic(HOOK,"begin",type(BATCH,LEVEL,CD_String)).astore(batch);
                    }
                    public void accept(CodeBuilder code,CodeElement e){
                        if(e instanceof InvokeInstruction call){
                            if(call.name().equalsString("setBlock")){
                                hits[0]++;code.aload(batch).invokestatic(HOOK,"place",type(CD_boolean,LEVEL,POS,STATE,CD_int,BATCH));return;
                            }
                            if(!end && call.name().equalsString("setBlockAndUpdate")){
                                hits[1]++;code.aload(batch).invokestatic(HOOK,"placeUpdated",type(CD_boolean,SERVER,POS,STATE,BATCH));return;
                            }
                            if(end && call.name().equalsString("destroyBlock")){
                                hits[1]++;code.aload(batch).invokestatic(HOOK,"remove",type(CD_boolean,SERVER_ACCESS,POS,CD_boolean,
                                    ClassDesc.of("net.minecraft.world.entity.Entity"),BATCH));return;
                            }
                        }
                        if(e instanceof ReturnInstruction){
                            hits[2]++;code.aload(batch);
                            if(end)code.invokestatic(HOOK,"finishEnd",type(CD_void,BATCH));
                            else code.invokestatic(HOOK,"finishPair",type(OPTIONAL,OPTIONAL,BATCH));
                        }
                        code.with(e);
                    }
                }));
            if(!Arrays.equals(hits,end?new int[]{1,1,1}:new int[]{2,1,2}))
                throw new IOException("Changed "+owner+" creation anchors "+Arrays.toString(hits));
            return bytes;
        });
    }
}
