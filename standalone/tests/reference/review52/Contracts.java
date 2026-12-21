package qa.unity52;

import com.mojang.serialization.MapCodec;
import java.lang.annotation.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.*;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.*;

@Mod("unity52") @Contracts.Mark(side=ElementType.TYPE,labels={"scan","active"})
public class Contracts {
    @Retention(RetentionPolicy.CLASS) @Target({ElementType.TYPE,ElementType.FIELD,ElementType.METHOD})
    public @interface Mark { ElementType side(); String[] labels() default {}; }
    @Mark(side=ElementType.FIELD) private static final int WATER=0xff12bc61;
    @Mark(side=ElementType.METHOD) static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static final List<BiomeModifier.Phase> phases=new ArrayList<>();
    static final PermissionDynamicContextKey<String> TEAM=new PermissionDynamicContextKey<>(String.class,"team",s->s);
    static final PermissionNode<Boolean> NODE=new PermissionNode<>("unity52","region",PermissionTypes.BOOLEAN,(player,id,context)->player!=null && context.length==1 && "owner".equals(context[0].getValue()),TEAM);
    static final PermissionNode<Boolean> ABSENT=new PermissionNode<>("unity52","unknown",PermissionTypes.BOOLEAN,(p,id,c)->true);
    static final class Color implements BiomeModifier {
        static final MapCodec<Color> CODEC=MapCodec.unit(Color::new);
        public MapCodec<Color> codec(){return CODEC;}
        public void modify(Holder<Biome> biome,Phase phase,ModifiableBiomeInfo.BiomeInfo.Builder cfg){
            if(!biome.is(Biomes.PLAINS))return;
            phases.add(phase);
            if(phase==Phase.MODIFY)cfg.getSpecialEffects().waterColor(WATER);
        }
    }
    static final class Subject extends Pig {
        int ticks,pre,post; boolean veto=true;
        Subject(Level level){super(EntityTypes.PIG,level);}
        @Override public void tick(){ticks++;}
    }
    static void ticks(Level world,java.util.function.Consumer<Entity> invoke){
        var mob=new Subject(world);invoke.accept(mob);
        check(mob.pre==1&&mob.post==0&&mob.ticks==0,"veto "+mob.pre+"/"+mob.post+"/"+mob.ticks);
        mob.veto=false;invoke.accept(mob);
        check(mob.pre==2 && mob.post==1 && mob.ticks==1,"allow");
    }
    public Contracts(IEventBus mod){
        var registry=DeferredRegister.create(NeoForgeRegistries.BIOME_MODIFIER_SERIALIZERS,"unity52");
        registry.register("color",()->Color.CODEC);registry.register(mod);
        var game=NeoForge.EVENT_BUS;
        game.addListener(EntityTickEvent.Pre.class,e->{if(e.getEntity() instanceof Subject s){s.pre++;e.setCanceled(s.veto);}});
        game.addListener(EntityTickEvent.Post.class,e->{if(e.getEntity() instanceof Subject s){s.post++;check(s.ticks==1,"post ordering");}});
        game.addListener(PermissionGatherEvent.Nodes.class,e->e.addNodes(NODE));
        game.addListener(RegisterCommandsEvent.class,e->e.getDispatcher().register(Commands.literal("unity52check").requires(s->s.getEntity()==null).executes(ctx->{
            var fabric=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("jei").orElseThrow();
            if(fabric.findPath("fabric.mod.json").isEmpty())fabric=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("architectury").orElseThrow();
            var root=fabric.getRootPath();
            check(root.equals(fabric.getRootPaths().getFirst()) && java.nio.file.Files.isRegularFile(root.resolve("fabric.mod.json"))
                && root.resolve("fabric.mod.json").equals(fabric.findPath("fabric.mod.json").orElseThrow()),"mod archive root");
            var mods=ModList.get();var file=mods.getModFileById("unity52").getFile();var data=file.getScanResult();
            check(mods.getAllScanData().stream().filter(it->it==data).count()==1 && mods.getAllScanData()==mods.getAllScanData(),"scan identity");
            check(data.getClasses().stream().anyMatch(c->c.clazz().getClassName().equals(Subject.class.getName()) && c.parent().getClassName().equals(Pig.class.getName())),"class metadata");
            var type=data.getAnnotatedBy(Mark.class,ElementType.TYPE).findFirst().orElseThrow();
            check(type.annotationData().get("labels").equals(List.of("scan","active")) && type.annotationData().get("side") instanceof net.neoforged.fml.loading.modscan.ModAnnotation.EnumHolder en && en.value().equals("TYPE"),"annotation values");
            check(data.getAnnotatedBy(Mark.class,ElementType.METHOD).anyMatch(a->a.memberName().equals("check(ZLjava/lang/String;)V")) && data.getAnnotatedBy(Mark.class,ElementType.FIELD).anyMatch(a->a.memberName().equals("WATER")),"field/method metadata");
            var w=ctx.getSource().getLevel();ticks(w,w::tickNonPassenger);
            var player=w.getServer().getPlayerList().getPlayers().getFirst();
            check(PermissionAPI.getPermission(player,NODE,TEAM.createContext("owner")) && !PermissionAPI.getPermission(player,NODE,TEAM.createContext("visitor")) && !PermissionAPI.getOfflinePermission(player.getUUID(),NODE,TEAM.createContext("owner")),"typed permissions");
            boolean denied=false;try{PermissionAPI.getPermission(player,ABSENT);}catch(net.neoforged.neoforge.server.permission.exceptions.UnregisteredPermissionException expected){denied=true;}check(denied,"unregistered permission");
            var names=PermissionAPI.getRegisteredNodes().stream().map(PermissionNode::getNodeName).sorted().toList();
            check(names.stream().anyMatch(n->n.startsWith("voicechat.")),"author permission nodes "+names);
            var plains=w.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
            check(plains.getWaterColor()==WATER && phases.equals(List.of(BiomeModifier.Phase.values())),"world biome "+plains.getWaterColor()+" "+phases);
            var dataMods=w.registryAccess().lookupOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS);
            check(dataMods.containsKey(Identifier.parse("unity52:color")) && dataMods.containsKey(Identifier.parse("unity52:pigs")),"data registry");
            check(plains.getMobSettings().getMobs(MobCategory.CREATURE).unwrap().stream().anyMatch(row->row.weight()==37 && row.value().type()==EntityTypes.PIG),"stock add_spawns");
            var marker=w.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE).getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE,Identifier.parse("unity52:marker")));
            check(plains.getGenerationSettings().features().get(net.minecraft.world.level.levelgen.GenerationStep.Decoration.VEGETAL_DECORATION.ordinal()).contains(marker),"worldgen step");
            System.out.println("U52 SERVER scan=file/type/field/method tick=2/1/1 water="+Integer.toHexString(plains.getWaterColor())+" phases="+phases+" permissions="+names);
            return 1;
        })));
        if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())Client.install();
    }
    static class Client {
        static boolean checked;
        static void install(){NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class,e->{
            var mc=net.minecraft.client.Minecraft.getInstance();if(checked || mc.level==null || mc.player==null)return;
            var plains=mc.level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value();
            check(plains.getWaterColor()==WATER,"client still has vanilla biome "+plains.getWaterColor());
            ticks(mc.level,mc.level::tickNonPassenger);checked=true;
            System.out.println("U52 CLIENT tick=2/1/1 synchronizedWater="+Integer.toHexString(plains.getWaterColor()));
        });}
    }
}
