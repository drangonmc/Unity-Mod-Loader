package net.minecraftforge.common.capabilities;
import java.lang.reflect.*;
public abstract class CapabilityToken<T> {
    protected CapabilityToken(){}
    final Class<?> target(){
        for(Class<?> c=getClass();c!=null;c=c.getSuperclass()){
            if(c.getGenericSuperclass() instanceof ParameterizedType p && p.getRawType()==CapabilityToken.class){
                Type t=p.getActualTypeArguments()[0];
                if(t instanceof ParameterizedType parameter)t=parameter.getRawType();
                if(t instanceof Class<?> type)return type;
            }
        }
        throw new IllegalStateException("CapabilityToken requires a concrete capability type: "+getClass().getName());
    }
    protected final String getType(){return target().getName().replace('.','/');}
}
