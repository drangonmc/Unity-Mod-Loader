package net.minecraftforge.client.event;
import mc.unity.adapter.forge.CommandBus;
import net.minecraft.client.input.KeyEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;

public interface InputEvent {
    record Key(KeyEvent getInfo,int getAction) implements RecordEvent,InputEvent {
        public static final EventBus<Key> BUS=new CommandBus<>();
        public int getKey(){return getInfo.key();}
        public int getScanCode(){return getInfo.scancode();}
        public int getModifiers(){return getInfo.modifiers();}
        public static void dispatch(KeyEvent event,int action){
            var bus=(CommandBus<Key>)BUS;
            if(!bus.empty())bus.dispatch(new Key(event,action));
        }
    }
}
