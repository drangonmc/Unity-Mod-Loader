package mc.unity.bootstrap;

import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class SpawnPatches {
    private static final ClassDesc MOB=ClassDesc.of("net.minecraft.world.entity.Mob");
    private static final ClassDesc PLAYER=ClassDesc.of("net.minecraft.world.entity.player.Player");
    private static final ClassDesc STATE=ClassDesc.of("net.minecraft.world.level.block.state.BlockState");
    private static final ClassDesc POS=ClassDesc.of("net.minecraft.core.BlockPos");
    private static final ClassDesc FACTORY=ClassDesc.of("net.minecraftforge.event.ForgeEventFactory");
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.adapter.forge.SpawnHooks");
    private static final MethodTypeDesc FINALIZE=MethodTypeDesc.ofDescriptor("(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/SpawnGroupData;)Lnet/minecraft/world/entity/SpawnGroupData;");
    private static final MethodTypeDesc SPEED=MethodTypeDesc.of(CD_float,STATE);
    private static final String SPAWNER="net/minecraft/world/level/BaseSpawner";

    private static byte[] redirect(ClassFile cf,ClassModel model,int[] count,Set<ClassDesc> owners){
        return cf.transformClass(model,ClassTransform.transformingMethodBodies((b,e)->{
            if(e instanceof InvokeInstruction i && i.opcode()==Opcode.INVOKEVIRTUAL && i.name().equalsString("finalizeSpawn") && i.typeSymbol().equals(FINALIZE) && (owners==null || owners.contains(i.owner().asSymbol()))){
                count[0]++;
                b.invokestatic(FACTORY,"onFinalizeSpawn",FINALIZE.insertParameterTypes(0,MOB));
            }else b.with(e);
        }));
    }
    static byte[] mod(byte[] input,ClassLoader loader){
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(loader).cached()));
        var model=cf.parse(input);
        var owners=new HashSet<ClassDesc>();
        for(var entry:model.constantPool())
            if(entry instanceof MethodRefEntry method && method.name().equalsString("finalizeSpawn") && method.typeSymbol().equals(FINALIZE)){
                var owner=method.owner().asSymbol();
                var seen=new HashSet<ClassDesc>();var current=owner;
                while(current!=null && seen.add(current)){
                    if(current.equals(MOB)){owners.add(owner);break;}
                    if(current.equals(CD_Object))break;
                    String path=current.descriptorString();
                    try(var stream=loader.getResourceAsStream(path.substring(1,path.length()-1)+".class")){
                        if(stream==null)break;
                        current=cf.parse(stream.readAllBytes()).superclass().map(c->c.asSymbol()).orElse(null);
                    }catch(IOException ex){throw new UncheckedIOException(ex);}
                }
            }
        if(owners.isEmpty())return input;
        var methods=new HashSet<String>();
        for(var method:model.methods())if(method.code().isPresent() && method.code().get().elementStream().anyMatch(e->
                e instanceof InvokeInstruction i && i.opcode()==Opcode.INVOKEVIRTUAL && i.name().equalsString("finalizeSpawn")
                && i.typeSymbol().equals(FINALIZE) && owners.contains(i.owner().asSymbol())))
            methods.add(method.methodName().stringValue()+method.methodType().stringValue());
        if(methods.isEmpty())return input;
        var reader=new org.objectweb.asm.ClassReader(input);
        var writer=new org.objectweb.asm.ClassWriter(reader,org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9,writer){
            @Override public org.objectweb.asm.MethodVisitor visitMethod(int flags,String name,String desc,String signature,String[] exceptions){
                var delegate=super.visitMethod(flags,name,desc,signature,exceptions);
                if(!methods.contains(name+desc))return delegate;
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9,delegate){
                    @Override public void visitMethodInsn(int op,String owner,String name,String desc,boolean itf){
                        if(op==org.objectweb.asm.Opcodes.INVOKEVIRTUAL && name.equals("finalizeSpawn") &&
                                desc.equals(FINALIZE.descriptorString()) && owners.contains(ClassDesc.ofInternalName(owner)))
                            super.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC,"net/minecraftforge/event/ForgeEventFactory",
                                "onFinalizeSpawn",FINALIZE.insertParameterTypes(0,MOB).descriptorString(),false);
                        else super.visitMethodInsn(op,owner,name,desc,itf);
                    }
                };
            }
        },0);
        return writer.toByteArray();
    }
    static void add(TransformPlan plan,boolean client){
        String path="/mc/unity/spawn-targets-"+(client?"client":"server")+".list";
        try(var input=Objects.requireNonNull(SpawnPatches.class.getResourceAsStream(path),path);
            var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
            for(var row:reader.lines().toList()){
                var fields=row.split(" ");String target=fields[0];
                if(target.equals(SPAWNER))continue;
                int expected=Integer.parseInt(fields[1]);
                plan.add(target,TransformPlan.Stage.EXTENSIONS, 28,"Forge spawning","finalizeSpawn calls",(cf,m)->{
                    int[] count={0};var bytes=redirect(cf,m,count,null);
                    if(count[0]!=expected)throw new IOException("Changed finalizeSpawn call count in "+target);
                    return bytes;
                });
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        plan.add(SPAWNER,TransformPlan.Stage.EXTENSIONS, 28,"Forge spawning","spawner data and finalization",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->md.methodName().equalsString("serverTick"),(out,e)->{
                if(!(e instanceof CodeModel body)){out.with(e);return;}
                var slots=new HashMap<String,Integer>();
                for(var element:body)if(element instanceof LocalVariable v)slots.put(v.name().stringValue(),v.slot());
                out.transformCode(body,(b,x)->{
                    b.with(x);
                    if(x instanceof LoadInstruction load && load.typeKind()==TypeKind.INT && Objects.equals(slots.get("hasNoConfiguration"),load.slot())){
                        hits[0]++;b.aload(slots.get("mob")).aload(1).aload(slots.get("input")).aload(0)
                            .invokestatic(FACTORY,"spawner",MethodTypeDesc.ofDescriptor("(ZLnet/minecraft/world/entity/Mob;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/storage/ValueInput;L"+SPAWNER+";)Z"));
                    }
                });
            }));if(hits[0]!=1)throw new IOException("Changed spawner initialization");return bytes;
        });
        plan.add("net/minecraft/world/entity/Mob",TransformPlan.Stage.EXTENSIONS, 28,"Forge spawning","spawn cancellation flag",(cf,m)->cf.transformClass(m,ClassTransform.endHandler(b->{
            var interfaces=new ArrayList<ClassDesc>();m.interfaces().forEach(v->interfaces.add(v.asSymbol()));interfaces.add(ClassDesc.of("mc.unity.adapter.forge.SpawnHooks$Mark"));b.withInterfaceSymbols(interfaces);
            b.withField("unitySpawnCancelled",CD_boolean,ClassFile.ACC_PRIVATE);
            for(String name:List.of("isSpawnCancelled","unitySpawnCancelled"))
                b.withMethodBody(name,MethodTypeDesc.of(CD_boolean),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(MOB,"unitySpawnCancelled",CD_boolean).ireturn());
            for(String name:List.of("setSpawnCancelled","unityCancelSpawn"))
                b.withMethodBody(name,MethodTypeDesc.of(CD_void,CD_boolean),ClassFile.ACC_PUBLIC,c->c.aload(0).invokestatic(HOOK,"beforeCancel",MethodTypeDesc.of(CD_void,MOB)).aload(0).iload(1).putfield(MOB,"unitySpawnCancelled",CD_boolean).return_());
        })));
        for(String target:List.of("net/minecraft/world/level/entity/PersistentEntitySectionManager","net/minecraft/server/level/WorldGenRegion")){
            boolean manager=target.endsWith("Manager");String method=manager?"addEntity":"addFreshEntity";
            plan.add(target,TransformPlan.Stage.EXTENSIONS, 28,"Forge spawning","reject cancelled spawns",(cf,m)->{
                int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString(method) && md.methodTypeSymbol().parameterCount()==(manager?2:1),new CodeTransform(){
                    public void atStart(CodeBuilder b){hits[0]++;var go=b.newLabel();b.aload(1).invokestatic(HOOK,"blocked",MethodTypeDesc.of(CD_boolean,CD_Object)).ifeq(go).iconst_0().ireturn().labelBinding(go);}
                    public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                }));if(hits[0]!=1)throw new IOException("Changed entity insertion in "+target);return bytes;
            });
        }
        plan.add("net/minecraft/world/entity/player/Player",TransformPlan.Stage.EXTENSIONS, 28,"Forge mining","break speed",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("getDestroySpeed")&&md.methodTypeSymbol().equals(SPEED),(b,e)->{
                if(e instanceof ReturnInstruction){hits[0]++;b.aload(0).aload(1).invokestatic(HOOK,"result",MethodTypeDesc.of(CD_float,CD_float,PLAYER,STATE));}b.with(e);
            }).andThen(ClassTransform.endHandler(b->b.withMethodBody("getDestroySpeed",MethodTypeDesc.of(CD_float,STATE,POS),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).aload(2).invokestatic(HOOK,"speed",MethodTypeDesc.of(CD_float,PLAYER,STATE,POS)).freturn()))));
            if(hits[0]!=1)throw new IOException("Changed mining speed return");return bytes;
        });
        plan.add("net/minecraft/world/level/block/state/BlockBehaviour",TransformPlan.Stage.EXTENSIONS, 28,"Forge mining","mining target",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("getDestroyProgress"),(b,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asSymbol().equals(PLAYER) && i.name().equalsString("getDestroySpeed") && i.typeSymbol().equals(SPEED)){
                    hits[0]++;b.aload(4).invokevirtual(PLAYER,"getDestroySpeed",MethodTypeDesc.of(CD_float,STATE,POS));
                }else b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed mining target");return bytes;
        });
    }
}
