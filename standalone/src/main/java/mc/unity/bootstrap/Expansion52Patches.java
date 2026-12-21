package mc.unity.bootstrap;

import java.io.IOException;

import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

final class Expansion52Patches {
    private static final String BIO="net/minecraft/world/level/biome/", BIOME=BIO+"Biome", REG="net/minecraft/core/MappedRegistry";
    private static final String NEO="net/neoforged/neoforge/common/world/ModifiableBiomeInfo", INFO=NEO+"$BiomeInfo", HOOK="mc/unity/adapter/neoforge/NeoBiomes";
    private static final String WEIGHT="net/minecraft/util/random/WeightedList$Builder", LIST="Ljava/util/List;";
    interface Change {void apply(ClassNode node) throws Exception;}
    private static void patch(TransformPlan plan,String type,String label,Change change){
        plan.addBytes(type,182,"NeoForge ecology",label,(cf,bytes)->{
            var reader=new ClassReader(bytes);var node=new ClassNode();reader.accept(node,0);change.apply(node);
            var writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);node.accept(writer);return writer.toByteArray();
        });
    }
    private static void require(boolean ok,String what)throws IOException{if(!ok)throw new IOException("Changed MC 26.2 "+what);}
    private static int expose(int access){return (access & ~(ACC_PRIVATE|ACC_PROTECTED)) | ACC_PUBLIC;}
    private static MethodNode method(ClassNode n,String name,String desc){var m=new MethodNode(ACC_PUBLIC,name,desc,null,null);n.methods.add(m);return m;}
    static void add(TransformPlan plan,boolean client){
        var levels=client?List.of("net/minecraft/server/level/ServerLevel","net/minecraft/client/multiplayer/ClientLevel"):List.of("net/minecraft/server/level/ServerLevel");
        patch(plan,"net/minecraft/world/item/TooltipFlag","NeoForge tooltip extension",n->n.interfaces.add("net/neoforged/neoforge/common/extensions/TooltipFlagExtension"));
        for(String level:levels)patch(plan,level,"native entity tick",node->{
            for(boolean passenger:List.of(false,true)){
                String name=passenger?"tickPassenger":"tickNonPassenger",call=passenger?"rideTick":"tick";
                int hits=0;
                for(var m:node.methods)if(m.name.equals(name))for(var ins:m.instructions.toArray())
                    if(ins instanceof MethodInsnNode i && i.name.equals(call) && i.owner.equals("net/minecraft/world/entity/Entity") && i.desc.equals("()V")){
                        m.instructions.set(i,new MethodInsnNode(INVOKESTATIC,"mc/unity/core/Events",passenger?"tickPassengerEntity":"tickEntity","(Lnet/minecraft/world/entity/Entity;)V"));hits++;
                    }
                require(hits==1,level+" "+name);
            }
        });
        patch(plan,"net/minecraft/world/level/gamerules/GameRules","official game rule registration access",n->{
            var required=new HashSet<>(List.of(
                "register(Ljava/lang/String;Lnet/minecraft/world/level/gamerules/GameRuleCategory;Lnet/minecraft/world/level/gamerules/GameRuleType;Lcom/mojang/brigadier/arguments/ArgumentType;Lcom/mojang/serialization/Codec;Ljava/lang/Object;Lnet/minecraft/world/flag/FeatureFlagSet;Lnet/minecraft/world/level/gamerules/GameRules$VisitorCaller;Ljava/util/function/ToIntFunction;)Lnet/minecraft/world/level/gamerules/GameRule;",
                "registerBoolean(Ljava/lang/String;Lnet/minecraft/world/level/gamerules/GameRuleCategory;Z)Lnet/minecraft/world/level/gamerules/GameRule;",
                "registerInteger(Ljava/lang/String;Lnet/minecraft/world/level/gamerules/GameRuleCategory;II)Lnet/minecraft/world/level/gamerules/GameRule;",
                "registerInteger(Ljava/lang/String;Lnet/minecraft/world/level/gamerules/GameRuleCategory;III)Lnet/minecraft/world/level/gamerules/GameRule;",
                "registerInteger(Ljava/lang/String;Lnet/minecraft/world/level/gamerules/GameRuleCategory;IIILnet/minecraft/world/flag/FeatureFlagSet;)Lnet/minecraft/world/level/gamerules/GameRule;"));
            for(var m:n.methods)if(required.remove(m.name+m.desc))m.access=expose(m.access);
            require(required.isEmpty(),"game rule registration "+required);
        });
        patch(plan,"net/minecraft/server/ReloadableServerResources","reload registry access",n->{
            String access="Lnet/minecraft/core/RegistryAccess;";
            n.fields.add(new FieldNode(ACC_PRIVATE|ACC_FINAL,"registryAccess",access,null,null));
            int hits=0;
            for(var m:n.methods)if(m.name.equals("<init>") && m.desc.startsWith("(Lnet/minecraft/core/LayeredRegistryAccess;"))for(var ins:m.instructions.toArray()){
                if(ins.getOpcode()==RETURN){
                    var set=new InsnList();set.add(new VarInsnNode(ALOAD,0));set.add(new VarInsnNode(ALOAD,1));
                    set.add(new MethodInsnNode(INVOKEVIRTUAL,"net/minecraft/core/LayeredRegistryAccess","compositeAccess","()Lnet/minecraft/core/RegistryAccess$Frozen;"));
                    set.add(new FieldInsnNode(PUTFIELD,n.name,"registryAccess",access));m.instructions.insertBefore(ins,set);hits++;
                }
            }require(hits==1,"reloadable registries");
        });
        patch(plan,"net/minecraft/network/Connection","native channel",n->{
            var channel=n.fields.stream().filter(f->f.name.equals("channel") && f.desc.equals("Lio/netty/channel/Channel;")).findFirst().orElseThrow();
            var m=method(n,"channel","()"+channel.desc);m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,channel.name,channel.desc);m.visitInsn(ARETURN);
        });
        final String player="net/minecraft/world/entity/player/Player",block="Lnet/minecraft/world/level/block/state/BlockState;",pos="Lnet/minecraft/core/BlockPos;",getter="Lnet/minecraft/world/level/BlockGetter;";
        String harvest="(L"+player+";"+block+getter+pos+")Z",events="net/neoforged/neoforge/event/EventHooks";
        patch(plan,"net/minecraft/world/level/block/state/BlockState","player-sensitive pick block",n->{n.interfaces.add("net/neoforged/neoforge/common/extensions/IBlockStateExtension");n.interfaces.add("net/minecraftforge/common/extensions/IForgeBlockState");});
        patch(plan,player,"contextual harvest",n->{
            var m=method(n,"hasCorrectToolForDrops","("+block+"Lnet/minecraft/world/level/Level;"+pos+")Z");
            for(int i=0;i<4;i++)m.visitVarInsn(ALOAD,i);m.visitMethodInsn(INVOKESTATIC,events,"doPlayerHarvestCheck",harvest);m.visitInsn(IRETURN);
        });
        for(String owner:List.of("net/minecraft/world/level/block/state/BlockBehaviour","net/minecraft/server/level/ServerPlayerGameMode")){
            boolean server=owner.endsWith("GameMode");
            patch(plan,owner,"contextual harvest query",n->{
                int hit=0;
                for(var m:n.methods)if(m.name.equals(server?"destroyBlock":"getDestroyProgress"))for(var ins:m.instructions.toArray()){
                    if(ins instanceof MethodInsnNode call && call.name.equals("hasCorrectToolForDrops") && call.desc.equals("("+block+")Z")){
                        var extra=new InsnList();extra.add(new VarInsnNode(ALOAD,server?0:3));
                        if(server)extra.add(new FieldInsnNode(GETFIELD,n.name,"level","Lnet/minecraft/server/level/ServerLevel;"));
                        extra.add(new VarInsnNode(ALOAD,server?1:4));m.instructions.insertBefore(call,extra);
                        m.instructions.set(call,new MethodInsnNode(INVOKESTATIC,events,"doPlayerHarvestCheck",harvest));hit++;
                    }
                }require(hit==1,owner+" harvest");
            });
        }
        String item="net/minecraft/world/item/Item",stack=item+"Stack",instance=item+"Instance",ability="Lnet/neoforged/neoforge/common/ItemAbility;";
        patch(plan,instance,"item-instance abilities",n->{
            var m=method(n,"canPerformAction","("+ability+")Z");m.visitVarInsn(ALOAD,0);
            m.visitMethodInsn(INVOKEINTERFACE,instance,"typeHolder","()Lnet/minecraft/core/Holder;",true);m.visitMethodInsn(INVOKEINTERFACE,"net/minecraft/core/Holder","value","()Ljava/lang/Object;",true);m.visitTypeInsn(CHECKCAST,item);
            m.visitVarInsn(ALOAD,0);m.visitVarInsn(ALOAD,1);m.visitMethodInsn(INVOKEVIRTUAL,item,"canPerformAction","(L"+instance+";"+ability+")Z");m.visitInsn(IRETURN);
        });
        patch(plan,item,"item-instance ability overload",n->{
            var m=method(n,"canPerformAction","(L"+instance+";"+ability+")Z");m.visitVarInsn(ALOAD,0);m.visitVarInsn(ALOAD,1);
            m.visitMethodInsn(INVOKESTATIC,"mc/unity/adapter/neoforge/ToolAbilities","stack","(L"+instance+";)L"+stack+";");m.visitVarInsn(ALOAD,2);
            m.visitMethodInsn(INVOKEVIRTUAL,item,"canPerformAction","(L"+stack+";"+ability+")Z");m.visitInsn(IRETURN);
        });
        if(client){
            String state="net/minecraft/client/renderer/entity/state/EntityRenderState",renderer="net/minecraft/client/renderer/entity/EntityRenderer";
            patch(plan,"net/minecraft/client/gui/GuiGraphicsExtractor","item decorations",n->{
                int hits=0;
                for(var m:n.methods)if(m.name.equals("itemDecorations")&&m.desc.endsWith("IILjava/lang/String;)V"))for(var ins:m.instructions.toArray()){
                    if(ins instanceof MethodInsnNode call && call.name.equals("popMatrix")){
                        var run=new InsnList();run.add(new VarInsnNode(ALOAD,2));String handler="net/neoforged/neoforge/client/ItemDecoratorHandler";
                        run.add(new MethodInsnNode(INVOKESTATIC,handler,"of","(Lnet/minecraft/world/item/ItemStack;)L"+handler+";"));
                        run.add(new VarInsnNode(ALOAD,0));run.add(new VarInsnNode(ALOAD,1));run.add(new VarInsnNode(ALOAD,2));run.add(new VarInsnNode(ILOAD,3));run.add(new VarInsnNode(ILOAD,4));
                        run.add(new MethodInsnNode(INVOKEVIRTUAL,handler,"render","(L"+n.name+";Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"));m.instructions.insert(call,run);hits++;
                    }
                }require(hits==1,"item decorator");
            });
            patch(plan,state,"name tag partial tick",n->{
                n.interfaces.add("mc/unity/client/NeoNameTags$Frame");n.fields.add(new FieldNode(ACC_PUBLIC,"unityNameTagDelta","F",null,null));
                var m=method(n,"unityNamePartialTick","()F");m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,state,"unityNameTagDelta","F");m.visitInsn(FRETURN);
            });
            patch(plan,"net/minecraft/client/gui/screens/Screen","screen Minecraft instance",n->{
                var m=method(n,"getMinecraft","()Lnet/minecraft/client/Minecraft;");
                m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"minecraft","Lnet/minecraft/client/Minecraft;");m.visitInsn(ARETURN);
            });
            NameTagPatches.add(plan);RenderStagePatches.add(plan);
            patch(plan,renderer,"name tag submissions",n->{
                n.interfaces.add("mc/unity/client/NeoNameTags$Renderer");
                var name=method(n,"unityName","(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;");
                name.visitVarInsn(ALOAD,0);name.visitVarInsn(ALOAD,1);name.visitMethodInsn(INVOKEVIRTUAL,renderer,"getNameTag",name.desc);name.visitInsn(ARETURN);
                var show=method(n,"unityShowName","(Lnet/minecraft/world/entity/Entity;D)Z");
                show.visitVarInsn(ALOAD,0);show.visitVarInsn(ALOAD,1);show.visitVarInsn(DLOAD,2);show.visitMethodInsn(INVOKEVIRTUAL,renderer,"shouldShowName",show.desc);show.visitInsn(IRETURN);
                int reads=0,draws=0;
                for(var m:n.methods){
                    if(m.name.equals("extractRenderState") && m.desc.equals("(Lnet/minecraft/world/entity/Entity;L"+state+";F)V")){
                        var init=new InsnList();init.add(new VarInsnNode(ALOAD,2));init.add(new VarInsnNode(FLOAD,3));init.add(new FieldInsnNode(PUTFIELD,state,"unityNameTagDelta","F"));
                        m.instructions.insert(init);reads++;
                    }
                    if(m.name.equals("submitNameDisplay"))for(var ins:m.instructions.toArray())if(ins instanceof MethodInsnNode i && i.name.equals("submitNameTag")){
                        var previous=ins.getPrevious();while(previous!=null && !(previous instanceof FieldInsnNode f && f.owner.equals(state) && (f.name.equals("nameTag")||f.name.equals("scoreText"))))previous=previous.getPrevious();
                        require(previous!=null,"text source of name tag");
                        if(((FieldInsnNode)previous).name.equals("scoreText"))continue;
                        var extra=new InsnList();extra.add(new VarInsnNode(ALOAD,0));extra.add(new VarInsnNode(ALOAD,1));m.instructions.insertBefore(i,extra);
                        m.instructions.set(i,new MethodInsnNode(INVOKESTATIC,"mc/unity/client/NeoNameTags","submit","(L"+i.owner+";"+i.desc.substring(1,i.desc.length()-2)+"L"+renderer+";L"+state+";)V"));draws++;
                    }
                }require(reads==1 && draws==1,"name display");
            });
        }
        for(var entry:Map.of("BiomeGenerationSettings$PlainBuilder",Set.of("carvers","features"),"MobSpawnSettings$Builder",Set.of("spawners","mobSpawnCosts","creatureGenerationProbability"),
              "BiomeSpecialEffects$Builder",Set.of("waterColor","grassColorModifier","foliageColorOverride","dryFoliageColorOverride","grassColorOverride")).entrySet()){
            patch(plan,BIO+entry.getKey(),"builder access",n->{
                var remaining=new HashSet<>(entry.getValue());
                for(var f:n.fields)if(remaining.remove(f.name))f.access=(f.access & ~(ACC_PUBLIC|ACC_PRIVATE)) | ACC_PROTECTED;
                require(remaining.isEmpty(),"biome builder fields "+remaining);
                if(entry.getKey().endsWith("PlainBuilder")){
                    var target=n.methods.stream().filter(m->m.name.equals("addFeatureStepsUpTo") && m.desc.equals("(I)V")).findFirst().orElseThrow();
                    target.access=(target.access & ~ACC_PRIVATE)|ACC_PROTECTED;
                }
            });
        }
        patch(plan,BIO+"MobSpawnSettings","spawn keys",n->{
            for(var key:Map.of("getSpawnerTypes","spawners","getEntityTypes","mobSpawnCosts").entrySet()){
                var m=method(n,key.getKey(),"()Ljava/util/Set;");m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,key.getValue(),"Ljava/util/Map;");
                m.visitMethodInsn(INVOKEINTERFACE,"java/util/Map","keySet","()Ljava/util/Set;",true);m.visitInsn(ARETURN);
            }
        });
        patch(plan,"net/minecraft/world/level/chunk/ChunkGenerator","refresh sorted features",n->{
            n.interfaces.add(HOOK+"$FeatureIndex");
            var field=n.fields.stream().filter(f->f.name.equals("featuresPerStep") && f.desc.equals("Ljava/util/function/Supplier;")).findFirst().orElseThrow();
            field.access &= ~ACC_FINAL;
            InvokeDynamicInsnNode factory=null;
            for(var ctor:n.methods)if(ctor.name.equals("<init>"))for(var ins:ctor.instructions.toArray())
                if(ins instanceof InvokeDynamicInsnNode indy && indy.desc.equals("(Lnet/minecraft/world/level/biome/BiomeSource;Ljava/util/function/Function;)Lcom/google/common/base/Supplier;")){
                    require(factory==null,"unique generation settings factory");factory=indy;
                }
            require(factory!=null,"chunk feature factory");
            // Fabric may have installed its own memoizing Supplier. Rebuild from the generator's
            // current biome source and settings lookup, without assuming a particular cache class.
            var m=method(n,"refreshFeaturesPerStep","()V");
            m.visitVarInsn(ALOAD,0);m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"biomeSource","Lnet/minecraft/world/level/biome/BiomeSource;");
            m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"generationSettingsGetter","Ljava/util/function/Function;");
            m.visitInvokeDynamicInsn(factory.name,factory.desc,factory.bsm,factory.bsmArgs);
            m.visitMethodInsn(INVOKESTATIC,"com/google/common/base/Suppliers","memoize","(Lcom/google/common/base/Supplier;)Lcom/google/common/base/Supplier;");
            m.visitFieldInsn(PUTFIELD,n.name,field.name,field.desc);m.visitInsn(RETURN);
        });
        patch(plan,REG,"synced biome registration info",n->{n.interfaces.add(HOOK+"$RegistrationInfos");
            var field=n.fields.stream().filter(f->f.name.equals("registrationInfos")&&f.desc.equals("Ljava/util/Map;")).findFirst().orElseThrow();
            var m=method(n,"unityRegistrationInfos","()Ljava/util/Map;");m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,field.name,field.desc);m.visitInsn(ARETURN);
        });
        patch(plan,WEIGHT,"mutable spawn weights",n->{
            var field=n.fields.stream().filter(f->f.name.equals("result")).findFirst().orElseThrow();
            field.desc=LIST;field.signature=null;n.interfaces.add(HOOK+"$WeightAccess");
            int[] hits=new int[3];
            for(var m:n.methods)for(var ins:m.instructions.toArray()){
                if(ins instanceof FieldInsnNode f && f.owner.equals(n.name)&&f.name.equals("result"))f.desc=LIST;
                if(!(ins instanceof MethodInsnNode i))continue;
                if(i.name.equals("builder") && i.owner.equals("com/google/common/collect/ImmutableList")){
                    var init=new InsnList();init.add(new TypeInsnNode(NEW,"java/util/ArrayList"));init.add(new InsnNode(DUP));init.add(new MethodInsnNode(INVOKESPECIAL,"java/util/ArrayList","<init>","()V"));m.instructions.insertBefore(i,init);m.instructions.remove(i);hits[0]++;
                }else if(i.owner.equals("com/google/common/collect/ImmutableList$Builder")){
                    if(i.name.equals("add")){m.instructions.set(i,new MethodInsnNode(INVOKEINTERFACE,"java/util/List","add","(Ljava/lang/Object;)Z",true));hits[1]++;}
                    if(i.name.equals("build")){m.instructions.set(i,new MethodInsnNode(INVOKESTATIC,"java/util/List","copyOf","(Ljava/util/Collection;)Ljava/util/List;",true));hits[2]++;}
                }
            }
            require(Arrays.equals(hits,new int[]{1,1,1}),"weighted list builder");
            var m=method(n,"unityWeights","()"+LIST);m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"result",LIST);m.visitInsn(ARETURN);
        });
        patch(plan,BIOME+"$ClimateSettings","public climate settings",n->{
            n.access=expose(n.access);for(var inner:n.innerClasses)if(inner.name.equals(n.name))inner.access=expose(inner.access);
            for(var m:n.methods)if(m.name.equals("<init>"))m.access=expose(m.access);
        });
        patch(plan,BIOME,"effective biome settings",Expansion52Patches::biome);
    }
    private static void biome(ClassNode n)throws IOException{
        n.interfaces.add(HOOK+"$Access");for(var inner:n.innerClasses)if(inner.name.equals(BIOME+"$ClimateSettings"))inner.access=expose(inner.access);
        var fields=List.of("climateSettings","specialEffects","generationSettings","mobSettings");
        var methods=List.of("getModifiedClimateSettings","getModifiedSpecialEffects","unityGenerationSettings","unitySpawnSettings");
        var components=List.of("climateSettings","effects","generationSettings","mobSpawnSettings");
        var network=new HashSet<String>();Handle last=null;
        for(var m:n.methods)if(m.name.equals("<clinit>"))for(var ins:m.instructions.toArray()){
            if(ins instanceof InvokeDynamicInsnNode i)for(var arg:i.bsmArgs)if(arg instanceof Handle h && h.getOwner().equals(n.name))last=h;
            if(ins instanceof FieldInsnNode f && f.getOpcode()==PUTSTATIC && f.name.equals("NETWORK_CODEC") && last!=null)network.add(last.getName());
        }
        require(network.size()==1,"network biome codec");
        for(var m:n.methods)if(network.contains(m.name))for(var ins:m.instructions.toArray())if(ins instanceof InvokeDynamicInsnNode i)
            for(var arg:i.bsmArgs)if(arg instanceof Handle h && h.getOwner().equals(n.name))network.add(h.getName());
        var descriptors=new ArrayList<String>();
        for(String field:fields)descriptors.add(n.fields.stream().filter(f->f.name.equals(field)).findFirst().orElseThrow().desc);
        // The on-disk direct codec continues to observe the original fields. The network codec sends effective values.
        for(var m:n.methods)if(!m.name.equals("<init>") && ((m.access&ACC_STATIC)==0 || network.contains(m.name)))
            for(var ins:m.instructions.toArray())if(ins instanceof FieldInsnNode f && f.getOpcode()==GETFIELD && f.owner.equals(n.name)){
                int k=fields.indexOf(f.name);if(k>=0)m.instructions.set(f,new MethodInsnNode(INVOKEVIRTUAL,n.name,methods.get(k),"()"+f.desc));
            }
        String info="L"+NEO+";";n.fields.add(new FieldNode(ACC_PRIVATE|ACC_VOLATILE,"unityBiomeInfo",info,null,null));
        var get=method(n,"modifiableBiomeInfo","()"+info);get.access|=ACC_SYNCHRONIZED;
        var ready=new Label();get.visitVarInsn(ALOAD,0);get.visitFieldInsn(GETFIELD,n.name,"unityBiomeInfo",info);get.visitJumpInsn(IFNONNULL,ready);
        get.visitVarInsn(ALOAD,0);get.visitTypeInsn(NEW,NEO);get.visitInsn(DUP);get.visitTypeInsn(NEW,INFO);get.visitInsn(DUP);
        for(int i=0;i<fields.size();i++){get.visitVarInsn(ALOAD,0);get.visitFieldInsn(GETFIELD,n.name,fields.get(i),descriptors.get(i));}
        get.visitMethodInsn(INVOKESPECIAL,INFO,"<init>","("+String.join("",descriptors)+")V");get.visitMethodInsn(INVOKESPECIAL,NEO,"<init>","(L"+INFO+";)V");get.visitFieldInsn(PUTFIELD,n.name,"unityBiomeInfo",info);
        get.visitLabel(ready);get.visitFrame(F_SAME,0,null,0,null);get.visitVarInsn(ALOAD,0);get.visitFieldInsn(GETFIELD,n.name,"unityBiomeInfo",info);get.visitInsn(ARETURN);
        for(int i=0;i<fields.size();i++){
            var m=method(n,methods.get(i),"()"+descriptors.get(i));var raw=new Label();
            m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"unityBiomeInfo",info);m.visitJumpInsn(IFNULL,raw);
            m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,"unityBiomeInfo",info);m.visitMethodInsn(INVOKEVIRTUAL,NEO,"get","()L"+INFO+";");
            m.visitMethodInsn(INVOKEVIRTUAL,INFO,components.get(i),"()"+descriptors.get(i));m.visitInsn(ARETURN);
            m.visitLabel(raw);m.visitFrame(F_SAME,0,null,0,null);m.visitVarInsn(ALOAD,0);m.visitFieldInsn(GETFIELD,n.name,fields.get(i),descriptors.get(i));m.visitInsn(ARETURN);
        }
    }
}
