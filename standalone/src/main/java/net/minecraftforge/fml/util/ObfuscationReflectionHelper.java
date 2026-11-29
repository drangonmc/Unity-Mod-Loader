package net.minecraftforge.fml.util;
public final class ObfuscationReflectionHelper {
    public static java.lang.reflect.Method findMethod(Class<?> owner,String name,Class<?>... args){
        try{var method=owner.getDeclaredMethod(name,args);method.setAccessible(true);return method;}
        catch(ReflectiveOperationException error){throw new IllegalArgumentException("Method "+owner.getName()+"."+name,error);}
    }
    public static java.lang.reflect.Field findField(Class<?> owner,String name){
        try{var field=owner.getDeclaredField(name);field.setAccessible(true);return field;}
        catch(ReflectiveOperationException error){throw new IllegalArgumentException("Field "+owner.getName()+"."+name,error);}
    }
}
