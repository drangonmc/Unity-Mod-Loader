package net.neoforged.fml;
import java.util.*;
import java.util.function.*;
import java.util.concurrent.*;
import java.util.stream.Stream;
public final class InterModComms {
    public record IMCMessage(String senderModId,String modId,String method,Supplier<?> messageSupplier) {}
    private static final Map<String,ConcurrentLinkedQueue<IMCMessage>> messages=new ConcurrentHashMap<>();
    public static boolean sendTo(String target,String method,Supplier<?> value) {
        var current=ModLoadingContext.get().getActiveNamespace();
        return sendTo(current,target,method,value);
    }
    public static boolean sendTo(String source,String target,String method,Supplier<?> value) {
        if(!ModList.get().isLoaded(target))return false;
        messages.computeIfAbsent(target,k->new ConcurrentLinkedQueue<>()).add(new IMCMessage(source,target,method,Objects.requireNonNull(value)));return true;
    }
    public static Stream<IMCMessage> getMessages(String target) {return getMessages(target, method->true);}
    public static Stream<IMCMessage> getMessages(String target, Predicate<String> methods) {
        var queue=messages.get(target);
        if(queue==null)return Stream.empty();
        return queue.stream().filter(message->methods.test(message.method()) && queue.remove(message));
    }
    public static synchronized void clear(){messages.clear();}
}
