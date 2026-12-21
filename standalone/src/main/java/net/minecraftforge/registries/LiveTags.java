package net.minecraftforge.registries;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraftforge.registries.tags.*;

/** Resolve membership on read so a tag view survives a data-pack reload. */
final class LiveTags<T> implements ITagManager<T> {
    private final ForgeRegistry<T> owner;
    private final Map<TagKey<T>,Set<? extends Supplier<T>>> fallback;
    LiveTags(ForgeRegistry<T> owner,Map<TagKey<T>,Set<? extends Supplier<T>>> fallback){
        this.owner=owner;
        this.fallback=fallback;
    }
    public TagKey<T> createTagKey(Identifier id){return TagKey.create(owner.registry.key(),id);}
    public TagKey<T> createOptionalTagKey(Identifier id,Set<? extends Supplier<T>> values){
        var key=createTagKey(id);
        addOptionalTagDefaults(key,values);
        return key;
    }
    private void validate(TagKey<T> tag){
        if(!owner.registry.key().equals(tag.registry()))throw new IllegalArgumentException("Foreign tag "+tag);
    }
    public void addOptionalTagDefaults(TagKey<T> key,Set<? extends Supplier<T>> defaults){
        validate(key);
        fallback.compute(key,(k,previous)->{
            var all=new LinkedHashSet<Supplier<T>>();
            if(previous!=null)all.addAll(previous);
            all.addAll(defaults);
            return Collections.unmodifiableSet(all);
        });
    }
    public boolean isKnownTagName(TagKey<T> key){
        validate(key);
        return fallback.containsKey(key) || owner.registry.get(key).isPresent();
    }
    public Stream<TagKey<T>> getTagNames(){
        return Stream.concat(owner.registry.getTags().map(named->named.key()),fallback.keySet().stream()).distinct();
    }
    public Stream<ITag<T>> stream(){return getTagNames().map(this::getTag);}
    public Iterator<ITag<T>> iterator(){return stream().iterator();}
    public Optional<IReverseTag<T>> getReverseTag(T value){
        return owner.getDelegate(value).map(ref->new IReverseTag<T>(){
            public Stream<TagKey<T>> getTagKeys(){
                return Stream.concat(ref.tags(),fallback.keySet().stream().filter(this::containsTag)).distinct();
            }
            public boolean containsTag(TagKey<T> key){return getTag(key).contains(value);}
        });
    }
    public ITag<T> getTag(TagKey<T> key){
        validate(key);
        return new ITag<T>(){
            public TagKey<T> getKey(){return key;}
            public Stream<T> stream(){
                var bound=owner.registry.get(key);
                if(bound.isPresent())return bound.get().stream().map(Holder::value);
                return fallback.getOrDefault(key,Set.of()).stream().map(Supplier::get)
                        .filter(Objects::nonNull).filter(owner::containsValue).distinct();
            }
            public Iterator<T> iterator(){return stream().iterator();}
            public boolean isEmpty(){return stream().findAny().isEmpty();}
            public int size(){return Math.toIntExact(stream().count());}
            public boolean contains(T value){return stream().anyMatch(v->v==value);}
            public Optional<T> getRandomElement(RandomSource random){
                var items=stream().toList();
                return items.isEmpty()?Optional.empty():Optional.of(items.get(random.nextInt(items.size())));
            }
            public boolean isBound(){return isKnownTagName(key);}
        };
    }
}
