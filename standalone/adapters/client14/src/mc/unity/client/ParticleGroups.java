package mc.unity.client;

import java.util.*;
import java.util.function.Function;
import net.minecraft.client.particle.*;
import net.neoforged.neoforge.client.event.RegisterParticleGroupsEvent;
import mc.unity.runtime.Platforms;

public final class ParticleGroups {
    private final Map<ParticleRenderType,Function<ParticleEngine,ParticleGroup<?>>> factories;
    private final List<ParticleRenderType> order;
    public ParticleGroups(List<ParticleRenderType> vanilla){
        var registered=new IdentityHashMap<ParticleRenderType,Function<ParticleEngine,ParticleGroup<?>>>();
        var layers=new ArrayList<>(vanilla);
        Platforms.clientModEvent(new RegisterParticleGroupsEvent(registered,layers));
        factories=Collections.unmodifiableMap(registered);
        order=List.copyOf(layers);
    }
    public List<ParticleRenderType> order(){return order;}
    public ParticleGroup<?> create(ParticleRenderType type,ParticleEngine engine){
        var factory=factories.get(type);
        return factory==null?null:Objects.requireNonNull(factory.apply(engine),"Particle group factory returned null");
    }
}
