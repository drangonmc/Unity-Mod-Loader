package net.minecraftforge.fml.util;
public final class ObfuscationReflectionHelper {
    public static class UnableToFindFieldException extends RuntimeException { public UnableToFindFieldException(Throwable cause){super(cause);} }
    public static class UnableToFindMethodException extends RuntimeException { public UnableToFindMethodException(Throwable cause){super(cause);} }
    public static java.lang.reflect.Method findMethod(Class<?> owner,String name,Class<?>... args){
        try{var method=owner.getDeclaredMethod(name,args);method.setAccessible(true);return method;}
        catch(ReflectiveOperationException error){throw new UnableToFindMethodException(error);}
    }
    public static java.lang.reflect.Field findField(Class<?> owner,String name){
        try{var field=owner.getDeclaredField(name);field.setAccessible(true);return field;}
        catch(ReflectiveOperationException error){throw new UnableToFindFieldException(error);}
    }
}
