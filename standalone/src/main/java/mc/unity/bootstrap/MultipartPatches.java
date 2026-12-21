package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import java.io.IOException;
import static java.lang.constant.ConstantDescs.*;
final class MultipartPatches {
    private static final String TYPE="net/neoforged/neoforge/entity/PartEntity", DRAGON="net/minecraft/world/entity/boss/enderdragon/EnderDragon", OLD=DRAGON+"Part", ENTITY="net/minecraft/world/entity/Entity", LEVEL="net/minecraft/world/level/Level";
    private static final ClassDesc PART=ClassDesc.ofInternalName(TYPE), MOB=ClassDesc.ofInternalName(ENTITY), HOOK=ClassDesc.of("mc.unity.adapter.neoforge.Multipart");
    private static MethodTypeDesc mt(String s){return MethodTypeDesc.ofDescriptor(s);}
    private static void implement(ClassBuilder b,ClassModel m,String name){var types=new ArrayList<ClassDesc>();m.interfaces().forEach(f->types.add(f.asSymbol()));types.add(ClassDesc.of(name));b.withInterfaceSymbols(types);}
    static void add(TransformPlan plan,boolean client){
        plan.add(ENTITY,TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart","parent interface",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->implement(b,m,"mc.unity.adapter.neoforge.Multipart$Parent"))));
        plan.add(DRAGON,TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart","dragon parts",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
            b.withMethodBody("isMultipartEntity",mt("()Z"),ClassFile.ACC_PUBLIC,c->c.iconst_1().ireturn());
            b.withMethodBody("getParts",MethodTypeDesc.of(PART.arrayType()),ClassFile.ACC_PUBLIC,c->c.aload(0).invokevirtual(ClassDesc.ofInternalName(DRAGON),"getSubEntities",mt("()[L"+OLD+";")).areturn());
        })));
        plan.add(OLD,TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart","parent and constructor",(cf,m)->{
            int[] hits={0};byte[] changed=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("<init>"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.opcode()==Opcode.INVOKESPECIAL && call.owner().asSymbol().equals(MOB) && call.name().equalsString("<init>")){
                    hits[0]++;b.pop2().aload(1).invokespecial(PART,"<init>",MethodTypeDesc.of(CD_void,MOB));
                }else b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed dragon constructor");
            return cf.transformClass(cf.parse(changed),ClassTransform.endHandler(b->b.withSuperclass(PART)));
        });
        for(String world:client?List.of("net/minecraft/server/level/ServerLevel","net/minecraft/client/multiplayer/ClientLevel"):List.of("net/minecraft/server/level/ServerLevel")){
            boolean local=world.contains("/client/");var me=ClassDesc.ofInternalName(world);var map=ClassDesc.of("java.util.Map");var impl=ClassDesc.of("java.util.concurrent.ConcurrentHashMap");
            plan.add(world,TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart","separate part index",(cf,m)->{
                int[] initialized={0},lookups={0};
                var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(out,e)->{
                    if(!(e instanceof CodeModel body)){out.with(e);return;}
                    var md=body.parent().orElseThrow();
                    boolean ctor=md.methodName().equalsString("<init>"),lookup=md.methodName().equalsString(local?"getEntity":"getEntityOrPart")&&md.methodType().equalsString("(I)L"+ENTITY+";");
                    out.transformCode(body,(b,x)->{
                        if(lookup && x instanceof ReturnInstruction){lookups[0]++;b.aload(0).iload(1).invokestatic(HOOK,"byId",mt("(L"+ENTITY+";L"+LEVEL+";I)L"+ENTITY+";"));}
                        b.with(x);
                        if(ctor && x instanceof InvokeInstruction i && i.opcode()==Opcode.INVOKESPECIAL && i.name().equalsString("<init>") && i.owner().asInternalName().equals(LEVEL)){
                            initialized[0]++;b.aload(0).new_(impl).dup().invokespecial(impl,"<init>",mt("()V")).putfield(me,"unityParts",map);
                        }
                    });
                }).andThen(ClassTransform.endHandler(b->{
                    implement(b,m,"mc.unity.adapter.neoforge.Multipart$Index");b.withField("unityParts",map,ClassFile.ACC_PRIVATE|ClassFile.ACC_FINAL);
                    b.withMethodBody("unityPartIndex",MethodTypeDesc.of(map),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(me,"unityParts",map).areturn());
                })));
                if(initialized[0]!=1 || lookups[0]==0)throw new IOException("Changed multipart level "+world);return bytes;
            });
            plan.add(world+"$EntityCallbacks",TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart","tracking lifetime",(cf,m)->{
                int[] hits={0,0};var data=cf.transformClass(m,ClassTransform.transformingMethods(md->md.methodType().equalsString("(L"+ENTITY+";)V"),(b,e)->{
                    if(!(e instanceof CodeModel body)){b.with(e);return;}
                    var name=body.parent().orElseThrow().methodName();boolean start=name.equalsString("onTrackingStart");
                    if(!start&&!name.equalsString("onTrackingEnd")){b.with(body);return;}
                    b.transformCode(body,(c,x)->{if(x instanceof ReturnInstruction){hits[start?0:1]++;c.aload(1).loadConstant(start?1:0).invokestatic(HOOK,"track",MethodTypeDesc.of(CD_void,MOB,CD_boolean));}c.with(x);});
                }));if(hits[0]==0||hits[1]==0)throw new IOException("Missing multipart tracking anchors "+world);return data;
            });
        }
        for(var route:Map.of("net/minecraft/world/entity/player/Player","itemAttackInteraction","net/minecraft/world/item/component/KineticWeapon","damageEntities","net/minecraft/server/level/ChunkMap","addEntity").entrySet()){
            plan.add(route.getKey(),TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart",route.getValue(),(cf,m)->{
                int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString(route.getValue()),(b,x)->{
                    if(x instanceof TypeCheckInstruction t && t.type().asInternalName().equals(OLD)){
                        hits[0]++;if(t.opcode()==Opcode.INSTANCEOF)b.instanceOf(PART);else b.checkcast(PART);
                    }else if(x instanceof FieldInstruction f && f.owner().asInternalName().equals(OLD) && f.name().equalsString("parentMob")){
                        hits[0]++;b.invokevirtual(PART,"getParent",MethodTypeDesc.of(MOB));
                    }else b.with(x);
                }));int expected=route.getValue().equals("addEntity")?1:3;
                if(hits[0]!=expected)throw new IOException("Changed multipart route "+route+" hits="+hits[0]);return bytes;
            });
        }
        plan.add(LEVEL,TransformPlan.Stage.EXTENSIONS, 30,"NeoForge multipart","spatial queries",(cf,m)->cf.transformClass(m,ClassTransform.transformingMethods(md->true,(out,e)->{
            if(!(e instanceof CodeModel body)){out.with(e);return;}var md=body.parent().orElseThrow();var name=md.methodName();var sig=md.methodTypeSymbol();
            if(!name.equalsString("getEntities")&&!name.equalsString("hasEntities")){out.with(body);return;}
            out.transformCode(body,(b,x)->{
                if(name.equalsString("getEntities") && sig.parameterCount()==3 && sig.parameterType(0).equals(MOB)){
                    if(x instanceof ReturnInstruction)b.aload(0).aload(1).aload(2).aload(3).invokestatic(HOOK,"appendUntyped",mt("(Ljava/util/List;L"+LEVEL+";L"+ENTITY+";Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"));
                }
                String args="L"+LEVEL+";Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;";
                if(x instanceof ReturnInstruction && name.equalsString("getEntities") && sig.parameterCount()==5)
                    b.aload(0).aload(1).aload(2).aload(3).aload(4).iload(5).invokestatic(HOOK,"append",mt("("+args+"Ljava/util/List;I)V"));
                if(x instanceof ReturnInstruction && name.equalsString("hasEntities"))
                    b.aload(0).aload(1).aload(2).aload(3).invokestatic(HOOK,"any",mt("(Z"+args+")Z"));
                b.with(x);
            });
        })));
    }
}

