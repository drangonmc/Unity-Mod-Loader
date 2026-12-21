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
        // Reserve built-ins during registration only; their factories remain owned by Minecraft.
        Function<ParticleEngine,ParticleGroup<?>> reserved=engine->{throw new IllegalStateException("Reserved vanilla particle group");};
        vanilla.forEach(type->registered.put(type,reserved));registered.put(ParticleRenderType.NO_RENDER,reserved);
        var layers=new ArrayList<>(vanilla);
        Platforms.clientModEvent(new RegisterParticleGroupsEvent(registered,layers));
        var custom=new IdentityHashMap<>(registered);
        custom.values().removeIf(factory->factory==reserved);
        factories=Collections.unmodifiableMap(custom);
        order=List.copyOf(layers);
    }
    public List<ParticleRenderType> order(){return order;}
    public ParticleGroup<?> create(ParticleRenderType type,ParticleEngine engine){
        var factory=factories.get(type);
        return factory==null?null:Objects.requireNonNull(factory.apply(engine),"Particle group factory returned null");
    }
}
