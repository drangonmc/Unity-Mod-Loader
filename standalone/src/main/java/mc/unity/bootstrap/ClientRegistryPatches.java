package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.ArrayList;

final class ClientRegistryPatches {
    private static final ClassDesc DATA=ClassDesc.of("mc.unity.client.ClientData");
    private static final String ROOT="net/minecraft/client/renderer/", DISPATCH=ROOT+"blockentity/BlockEntityRenderDispatcher";
    private static final String FRUSTUM="L"+ROOT+"culling/Frustum;", ENTITY="Lnet/minecraft/world/level/block/entity/BlockEntity;";
    private static final String OVERLAY="L"+ROOT+"feature/ModelFeatureRenderer$CrumblingOverlay;", STATE="L"+ROOT+"blockentity/state/BlockEntityRenderState;";
    private static final String ORIGINAL="("+ENTITY+"F"+OVERLAY+"Z)"+STATE;
    private static MethodTypeDesc sig(String desc){return MethodTypeDesc.ofDescriptor(desc);}
    static void add(TransformPlan plan){
        plan.add(ROOT+"blockentity/BlockEntityRenderer",TransformPlan.Stage.CONTENT, 9,"NeoForge renderer","bounds interface",(cf,model)->{
            var faces=new ArrayList<>(model.interfaces().stream().map(c->c.asSymbol()).toList());
            faces.add(ClassDesc.of("net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension"));
            return cf.transformClass(model,ClassTransform.endHandler(b->b.withInterfaceSymbols(faces)));
        });
        plan.add(DISPATCH,TransformPlan.Stage.CONTENT, 9,"NeoForge renderer","frustum overload",(cf,model)->cf.transformClass(model,ClassTransform.endHandler(b->
            b.withMethodBody("tryExtractRenderState",sig("("+ENTITY+"F"+OVERLAY+"Z"+FRUSTUM+")"+STATE),ClassFile.ACC_PUBLIC,code->{
                var ok=code.newLabel();code.aload(0).aload(1).aload(5).invokestatic(DATA,"visible",sig("(L"+DISPATCH+";"+ENTITY+FRUSTUM+")Z"))
                    .ifne(ok).aconst_null().areturn().labelBinding(ok).aload(0).aload(1).fload(2).aload(3).iload(4)
                    .invokevirtual(ClassDesc.ofInternalName(DISPATCH),"tryExtractRenderState",sig(ORIGINAL)).areturn();
            }))));
        plan.add(ROOT+"extract/LevelExtractor",TransformPlan.Stage.CONTENT, 9,"NeoForge renderer","custom renderer bounds",(cf,model)->{
            int[] hits={0};var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("extractVisibleBlockEntities"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(DISPATCH) && i.name().equalsString("tryExtractRenderState") && i.type().equalsString(ORIGINAL)){
                    hits[0]++;int flag=b.allocateLocal(TypeKind.INT),overlay=b.allocateLocal(TypeKind.REFERENCE),tick=b.allocateLocal(TypeKind.FLOAT),
                        tile=b.allocateLocal(TypeKind.REFERENCE),dispatcher=b.allocateLocal(TypeKind.REFERENCE);
                    var ok=b.newLabel();var end=b.newLabel();
                    b.istore(flag).astore(overlay).fstore(tick).astore(tile).astore(dispatcher)
                     .aload(dispatcher).aload(tile).aload(1).invokevirtual(ClassDesc.of("net.minecraft.client.Camera"),"getCullFrustum",sig("()"+FRUSTUM))
                     .invokestatic(DATA,"customVisible",sig("(L"+DISPATCH+";"+ENTITY+FRUSTUM+")Z")).ifne(ok).aconst_null().goto_(end)
                     .labelBinding(ok).aload(dispatcher).aload(tile).fload(tick).aload(overlay).iload(flag).with(e).labelBinding(end);return;
                }
                b.with(e);
            }));if(hits[0]!=2)throw new IOException("Changed block entity extraction sites "+hits[0]);return bytes;
        });
        String debug="net/minecraft/client/gui/components/debug/";
        plan.add(debug+"DebugScreenEntries",TransformPlan.Stage.CONTENT, 9,"NeoForge debug entries","live profiles",(cf,model)->{
            int[] hits={0};var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<clinit>"),(b,e)->{
                if(e instanceof FieldInstruction field && field.opcode()==Opcode.PUTSTATIC && field.owner().asInternalName().equals(debug+"DebugScreenEntries") &&
                        (field.name().equalsString("PROFILES") || field.name().equalsString("ENTRIES_BY_ID"))){
                    hits[0]++;b.invokestatic(DATA,field.name().equalsString("PROFILES")?"profiles":"entries",sig("(Ljava/util/Map;)Ljava/util/Map;"));
                }
                b.with(e);
            }));if(hits[0]!=2)throw new IOException("Unexpected debug entry maps");return bytes;
        });
        plan.add(debug+"DebugScreenEntryList",TransformPlan.Stage.CONTENT, 9,"NeoForge debug entries","before reading profile",(cf,model)->{
            int[] hits={0};var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<init>"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(debug+"DebugScreenEntryList") && i.name().equalsString("load") && i.type().equalsString("()V")){
                    hits[0]++;b.invokestatic(DATA,"debug",sig("()V"));
                }
                b.with(e);
            }));if(hits[0]!=1)throw new IOException("Unexpected debug profile loading anchor");return bytes;
        });
    }
}
