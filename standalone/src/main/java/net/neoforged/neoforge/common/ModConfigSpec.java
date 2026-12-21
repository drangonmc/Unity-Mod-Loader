package net.neoforged.neoforge.common;

import com.electronwill.nightconfig.core.*;
import java.util.*;
import java.util.function.*;
import net.neoforged.fml.config.*;

/** Typed TOML specifications and immutable path definitions owned by one mod config. */
public final class ModConfigSpec implements IConfigSpec {
    public enum RestartType { NONE, WORLD, GAME }
    public static class ConfigValue<T> implements Supplier<T> {
        private List<String> path;
        private String comment;
        private String translation;
        private RestartType restart;
        private final T initial;
        private final Function<Object, T> decode;
        private ModConfigSpec spec;
        private Builder builder;
        public Builder next(){return builder;}
        ConfigValue(T initial, Function<Object, T> decode) {
            this.initial = Objects.requireNonNull(initial);
            this.decode = decode;
        }
        public T get() {
            var config = spec.loaded;
            return config == null ? initial : decode.apply(config.config().get(path));
        }
        public T getDefault(){return initial;}
        public void set(T value){
            var active=Objects.requireNonNull(spec,"Unbuilt config spec").activeConfig();
            if(!accepts(value))throw new IllegalArgumentException("Invalid config value at "+path);
            active.config().set(path,value instanceof Enum<?> e?e.name():value);
        }
        public void save(){Objects.requireNonNull(spec,"Unbuilt config spec").save();}
        public String getTranslationKey(){return translation;}
        public List<String> getPath() { return path; }
        boolean accepts(Object value) {
            try {
                return value != null && decode.apply(value) != null;
            } catch (RuntimeException invalid) {
                return false;
            }
        }
    }
    public static final class BooleanValue extends ConfigValue<Boolean> {
        public boolean getAsBoolean() { return get(); }
        BooleanValue(boolean v) { super(v, Boolean.class ::cast); }
    }
    public static final class DoubleValue extends ConfigValue<Double> {
        DoubleValue(double v, double min, double max) {
            super(v, raw -> {
                double n = ((Number)raw).doubleValue();
                return n >= min && n <= max ? n : null;
            });
        }
    }
    public static final class LongValue extends ConfigValue<Long> {
        LongValue(long v, long min, long max) {
            super(v, raw -> {
                if (!(raw instanceof Integer || raw instanceof Long))
                    return null;
                long n = ((Number)raw).longValue();
                return n >= min && n <= max ? n : null;
            });
        }
    }
    public static final class IntValue extends ConfigValue<Integer> {
        IntValue(int v, int min, int max) {
            super(v, raw -> {
                if (!(raw instanceof Integer || raw instanceof Long))
                    return null;
                long n = ((Number)raw).longValue();
                return n >= min && n <= max ? (int)n : null;
            });
        }
    }
    public static final class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        EnumValue(E v, Predicate<Object> valid) {
            super(v, raw -> {
                E value = raw instanceof String s ? Enum.valueOf(v.getDeclaringClass(), s)
                                                  : v.getDeclaringClass().cast(raw);
                return valid.test(value) ? value : null;
            });
        }
    }
    public static final class Builder {
        private final List<String> path = new ArrayList<>();
        private final Map<List<String>, ConfigValue<?>> values = new LinkedHashMap<>();
        private boolean built;
        private String comment;
        private String translation;
        private RestartType restart = RestartType.NONE;
        public Builder push(String section) {
            path.addAll(parts(section));
            return this;
        }
        public Builder pop() { return pop(1); }
        public Builder pop(int count) {
            path.subList(path.size() - count, path.size()).clear();
            return this;
        }
        public Builder comment(String text) {
            comment = text;
            return this;
        }
        public Builder comment(String... text) {
            comment = String.join("\n", text);
            return this;
        }
        public Builder worldRestart() {
            restart = RestartType.WORLD;
            return this;
        }
        public Builder gameRestart() {
            restart = RestartType.GAME;
            return this;
        }
        private static List<String> parts(String key) {
            var parts = List.of(key.split("\\.", -1));
            if (parts.stream().anyMatch(String::isBlank))
                throw new IllegalArgumentException(key);
            return parts;
        }
        private <V extends ConfigValue<?>> V put(String key, V value) {return put(parts(key),value);}
        private <V extends ConfigValue<?>> V put(List<String> key, V value) {
            if(key.isEmpty() || key.stream().anyMatch(String::isBlank))throw new IllegalArgumentException("Empty config path");
            if (built)
                throw new IllegalStateException("Config builder closed");
            ConfigValue<?> entry = value;
            var full = new ArrayList<>(path);
            full.addAll(key);
            entry.builder=this;
            entry.path = List.copyOf(full);
            if (!entry.accepts(entry.initial) || values.putIfAbsent(entry.path, entry) != null)
                throw new IllegalArgumentException("Invalid default or duplicate config path " + full);
            entry.comment = comment;
            entry.translation = translation; translation = null;
            entry.restart = restart;
            comment = null;
            restart = RestartType.NONE;
            return value;
        }
        public Builder translation(String key) { translation=Objects.requireNonNull(key); return this; }
        public <T> org.apache.commons.lang3.tuple.Pair<T,ModConfigSpec> configure(Function<Builder,T> factory) {
            T settings = factory.apply(this);
            return org.apache.commons.lang3.tuple.Pair.of(settings, build());
        }
        public BooleanValue define(String k, boolean v) { return put(k, new BooleanValue(v)); }
        @SuppressWarnings("unchecked")
        public <T> ConfigValue<T> define(String k,T value) {
            Objects.requireNonNull(value);
            return put(k,new ConfigValue<>(value,raw -> {
                if(value instanceof List<?>)return raw instanceof List<?> ? (T)raw : null;
                if(value instanceof Enum<?> e) {
                    if(raw instanceof String name)return (T)Enum.valueOf((Class)e.getDeclaringClass(),name);
                    return e.getDeclaringClass().isInstance(raw)?(T)raw:null;
                }
                if(value instanceof Number && raw instanceof Number n) {
                    if(value instanceof Double)return Double.isFinite(n.doubleValue())?(T)Double.valueOf(n.doubleValue()):null;
                    if(value instanceof Float)return Float.isFinite(n.floatValue())?(T)Float.valueOf(n.floatValue()):null;
                    var exact=new java.math.BigDecimal(n.toString());
                    if(value instanceof Integer)return (T)Integer.valueOf(exact.intValueExact());
                    if(value instanceof Long)return (T)Long.valueOf(exact.longValueExact());
                    if(value instanceof Short)return (T)Short.valueOf(exact.shortValueExact());
                    if(value instanceof Byte)return (T)Byte.valueOf(exact.byteValueExact());
                }
                return value.getClass().isInstance(raw)?(T)raw:null;
            }));
        }
        public <T> ConfigValue<T> define(String k, T v, Predicate<Object> valid) {
            return put(k, new ConfigValue<>(v, raw -> valid.test(raw) ? (T)raw : null));
        }
        public IntValue defineInRange(String k, int v, int lo, int hi) {
            return put(k, new IntValue(v, lo, hi));
        }
        public LongValue defineInRange(String k, long v, long lo, long hi) {
            return put(k, new LongValue(v, lo, hi));
        }
        public DoubleValue defineInRange(String k, double v, double lo, double hi) {
            return put(k, new DoubleValue(v, lo, hi));
        }
        public <E extends Enum<E>> EnumValue<E> defineEnum(String key,E value){return defineEnum(key,value,e->true);}
        public <E extends Enum<E>> EnumValue<E> defineEnum(String k, E v, Predicate<Object> valid) {
            return put(k, new EnumValue<>(v, valid));
        }
        private <T> ConfigValue<List<? extends T>> list(List<String> path,List<? extends T> initial,Predicate<Object> valid,boolean empty) {
            var defaults=List.copyOf(initial);
            return put(path,new ConfigValue<>(defaults,raw->{
                if(!(raw instanceof List<?> list) || (!empty && !defaults.isEmpty() && list.isEmpty()) || !list.stream().allMatch(valid))return null;
                @SuppressWarnings("unchecked") var result=(List<T>)List.copyOf(list);
                return result;
            }));
        }
        public <T> ConfigValue<List<? extends T>> defineList(String path, List<? extends T> defaults, Predicate<Object> valid) {
            return list(parts(path),defaults,valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(String path, List<? extends T> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(parts(path),defaults,valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(String path, Supplier<List<? extends T>> defaults, Predicate<Object> valid) {
            return list(parts(path),defaults.get(),valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(String path, Supplier<List<? extends T>> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(parts(path),defaults.get(),valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> path, List<? extends T> defaults, Predicate<Object> valid) {
            return list(path,defaults,valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> path, List<? extends T> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(path,defaults,valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> path, Supplier<List<? extends T>> defaults, Predicate<Object> valid) {
            return list(path,defaults.get(),valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineList(List<String> path, Supplier<List<? extends T>> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(path,defaults.get(),valid,false);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String path, List<? extends T> defaults, Predicate<Object> valid) {
            return list(parts(path),defaults,valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String path, List<? extends T> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(parts(path),defaults,valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String path, Supplier<List<? extends T>> defaults, Predicate<Object> valid) {
            return list(parts(path),defaults.get(),valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String path, Supplier<List<? extends T>> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(parts(path),defaults.get(),valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> path, List<? extends T> defaults, Predicate<Object> valid) {
            return list(path,defaults,valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> path, List<? extends T> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(path,defaults,valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> path, Supplier<List<? extends T>> defaults, Predicate<Object> valid) {
            return list(path,defaults.get(),valid,true);
        }
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(List<String> path, Supplier<List<? extends T>> defaults, Supplier<T> newElement, Predicate<Object> valid) {
            return list(path,defaults.get(),valid,true);
        }
        public ModConfigSpec build() {
            if (built)
                throw new IllegalStateException("Already built");
            built = true;
            return new ModConfigSpec(values);
        }
    }
    private final List<ConfigValue<?>> values;
    private final ConfigSpec schema = new ConfigSpec();
    private volatile ILoadedConfig loaded;
    private ModConfigSpec(Map<List<String>, ConfigValue<?>> values) {
        this.values = List.copyOf(values.values());
        this.values.forEach(v -> {
            v.spec=this;
            schema.define(v.path, ()->v.initial instanceof Enum<?> e?e.name():v.initial,v::accepts);
        });
    }
    private ILoadedConfig activeConfig(){return Objects.requireNonNull(loaded,"Config is not loaded");}
    public void save(){activeConfig().save();}
    public boolean isEmpty() { return values.isEmpty(); }
    public boolean isLoaded() { return loaded != null; }
    public void validateSpec(ModConfig config) {
        if (config.getSpec() != this)
            throw new IllegalArgumentException("Config spec owner");
    }
    public boolean unityValuesCorrect(UnmodifiableCommentedConfig config) {return schema.isCorrect(config instanceof Config mutable?mutable:Config.copy(config));}
    public boolean isCorrect(UnmodifiableCommentedConfig config) {return unityValuesCorrect(config)
        && values.stream().allMatch(field->field.comment==null || Objects.equals(config.getComment(field.path),field.comment));}
    public void correct(CommentedConfig config) {correct(config,(a,p,o,n)->{},(a,p,o,n)->{});}
    public int correct(CommentedConfig config,ConfigSpec.CorrectionListener listener) {
        return correct(config,listener,(a,p,o,n)->{});
    }
    public int correct(CommentedConfig config,ConfigSpec.CorrectionListener listener,ConfigSpec.CorrectionListener comments) {
        int changes=schema.correct(config,listener);
        for(var field:values) {
            var old=config.getComment(field.path);
            if(field.comment!=null && !Objects.equals(old,field.comment)){
                config.setComment(field.path,field.comment);
                comments.onCorrect(old==null?ConfigSpec.CorrectionAction.ADD:ConfigSpec.CorrectionAction.REPLACE,field.path,old,field.comment);
            }
        }
        return changes;
    }
    public void acceptConfig(ILoadedConfig loaded) { this.loaded = loaded; }
}
