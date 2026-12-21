package qa.target54;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.components.debug.*;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.item.properties.conditional.*;
import net.minecraft.client.renderer.state.level.ParticleGroupRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.*;

public final class ClientMod {
    static final Set<String> seen=Collections.synchronizedSet(new HashSet<>());
    static final Identifier ID=Identifier.parse("nativeevents:probe");
    static final ParticleRenderType GROUP=new ParticleRenderType("nativeevents:custom","Q");
    static final AtomicInteger reloads=new AtomicInteger();
    static boolean spawned,again;
    static void once(String label){if(seen.add(label))System.out.println("U54 "+label);}
    public static void start(IEventBus bus){
        PresentationChecks.install(bus);
        bus.addListener(RegisterGuiLayersEvent.class,e->{
            once("HUD REGISTER");e.registerAboveAll(ID,(g,t)->once("HUD DRAW"));
        });
        bus.addListener(AddClientReloadListenersEvent.class,e->{
            once("RELOAD REGISTER");e.addListener(ID,(ResourceManagerReloadListener)m->System.out.println("U54 RELOAD APPLY "+reloads.incrementAndGet()));
        });
        bus.addListener(RegisterDebugEntriesEvent.class,e->{
            e.register(ID,(out,level,client,server)->{});if(!e.isRegistered(ID))throw new AssertionError("debug key");once("DEBUG REGISTER");
        });
        bus.addListener(RegisterConditionalItemModelPropertyEvent.class,e->{
            var codec=com.mojang.serialization.MapCodec.unit(new IsUsingItem());e.register(ID,codec);
            var json=new com.google.gson.JsonObject();json.addProperty("property",ID.toString());
            if(!(ConditionalItemModelProperties.MAP_CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow() instanceof IsUsingItem))
                throw new AssertionError("conditional model codec");
            once("CONDITIONAL DECODE");
        });
        bus.addListener(RegisterParticleGroupsEvent.class,e->{
            for(var type:List.of(ParticleRenderType.SINGLE_QUADS,ParticleRenderType.ITEM_PICKUP,ParticleRenderType.ELDER_GUARDIANS,ParticleRenderType.NO_RENDER)){
                try{e.register(type,NoRenderParticleGroup::new);throw new AssertionError("duplicate vanilla group "+type);}
                catch(IllegalArgumentException expected){}
            }
            once("VANILLA GROUPS REJECTED");
            e.register(GROUP,engine->{
                once("PARTICLE FACTORY");
                return new NoRenderParticleGroup(engine){
                    public ParticleGroupRenderState extractRenderState(Frustum f,Camera c,float t){
                        once("PARTICLE EXTRACT");return super.extractRenderState(f,c,t);
                    }
                };
            });
            once("PARTICLE REGISTER");
        });
        NeoForge.EVENT_BUS.addListener(ExtractLevelRenderStateEvent.class,e->{
            var mc=Minecraft.getInstance();
            if(e.getLevel()!=mc.level || e.getLevelExtractor()==null || e.getRenderState()==null || e.getCamera()==null || e.getFrustum()==null || e.getDeltaTracker()==null)
                throw new AssertionError("incorrect level or extraction context");
            once("LEVEL EXTRACT");
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class,e->{
            var mc=Minecraft.getInstance();
            if(mc.player==null || mc.level==null)return;
            if(DebugScreenEntries.getEntry(ID)==null)throw new AssertionError("debug entry missing from game map");once("DEBUG READ");
            if(!spawned){
                spawned=true;
                var particle=new NoRenderParticle(mc.level,mc.player.getX(),mc.player.getY()+1,mc.player.getZ()){
                    public ParticleRenderType getGroup(){return GROUP;}
                };particle.setLifetime(200);mc.particleEngine.add(particle);
            }
            if(!again && seen.contains("PARTICLE EXTRACT") && seen.contains("HUD DRAW")){
                again=true;mc.reloadResourcePacks().thenRun(()->once("RELOAD COMPLETE"));
            }
        });
    }
}
