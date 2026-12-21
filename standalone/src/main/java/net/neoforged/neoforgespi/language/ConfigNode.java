package net.neoforged.neoforgespi.language;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.util.*;

record ConfigNode(Object root) implements IConfigurable {
    static Map<String,Object> fields(Object value){
        if(value instanceof UnmodifiableConfig table)return Map.copyOf(table.valueMap());
        if(!(value instanceof Map<?,?> map))return Map.of();
        var result=new LinkedHashMap<String,Object>();
        map.forEach((key,element)->result.put(key.toString(),element));
        return Collections.unmodifiableMap(result);
    }
    @Override @SuppressWarnings("unchecked")
    public <T> Optional<T> getConfigElement(String... path){
        var current=root;
        for(String key:path){
            if(current instanceof UnmodifiableConfig m)current=m.get(List.of(key));
            else if(current instanceof Map<?,?> m)current=m.get(key);
            else return Optional.empty();
        }
        return Optional.ofNullable((T)current);
    }
}
