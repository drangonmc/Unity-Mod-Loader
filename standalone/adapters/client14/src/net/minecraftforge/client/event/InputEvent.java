/* Copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.client.event;
import mc.unity.adapter.forge.CommandBus;
import net.minecraft.client.input.KeyEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;

public interface InputEvent {
    interface MouseButton extends InputEvent {
        net.minecraft.client.input.MouseButtonInfo getInfo();
        int getAction();
        default int getButton(){return getInfo().button();}
        default int getModifiers(){return getInfo().modifiers();}
        record Pre(net.minecraft.client.input.MouseButtonInfo getInfo, int getAction)
            implements MouseButton, RecordEvent, net.minecraftforge.eventbus.api.event.characteristic.Cancellable {
            public static final net.minecraftforge.eventbus.api.bus.CancellableEventBus<Pre> BUS = new mc.unity.adapter.forge.CancelBus<>(Pre.class);
            public static boolean fire(net.minecraft.client.input.MouseButtonInfo info,int action) {
                boolean cancelled=BUS.hasListeners() && BUS.post(new Pre(info,action));
                var kind=net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre.class;
                if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(kind))return cancelled;
                var event=new net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre(info,action);
                event.setCanceled(cancelled);return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled() || cancelled;
            }
        }
        record Post(net.minecraft.client.input.MouseButtonInfo getInfo, int getAction) implements MouseButton, RecordEvent {
            public static final EventBus<Post> BUS=EventBus.create(Post.class);
            public static void fire(net.minecraft.client.input.MouseButtonInfo button,int action){
                if(BUS.hasListeners())BUS.post(new Post(button,action));
                if(mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Post.class))
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                        new net.neoforged.neoforge.client.event.InputEvent.MouseButton.Post(button,action));
            }
        }
    }
    record MouseScrollingEvent(double getDeltaX,double getDeltaY,boolean isLeftDown,boolean isMiddleDown,
            boolean isRightDown,double getMouseX,double getMouseY)
            implements net.minecraftforge.eventbus.api.event.characteristic.Cancellable,InputEvent,RecordEvent {
        public static final net.minecraftforge.eventbus.api.bus.CancellableEventBus<MouseScrollingEvent> BUS=
            net.minecraftforge.eventbus.api.bus.CancellableEventBus.create(MouseScrollingEvent.class);
        public static boolean fire(net.minecraft.client.MouseHandler handler,double x,double y){
            return BUS.hasListeners() && BUS.post(new MouseScrollingEvent(x,y,handler.isLeftPressed(),handler.isMiddlePressed(),
                handler.isRightPressed(),handler.xpos(),handler.ypos()));
        }
    }
    record Key(KeyEvent getInfo,int getAction) implements RecordEvent,InputEvent {
        public static final EventBus<Key> BUS=new CommandBus<>();
        public int getKey(){return getInfo.key();}
        public int getScanCode(){return getInfo.scancode();}
        public int getModifiers(){return getInfo.modifiers();}
        public static void dispatch(KeyEvent event,int action){
            mc.unity.client.ClientSurface.key(event,action);
            var bus=(CommandBus<Key>)BUS;
            if(!bus.empty())bus.dispatch(new Key(event,action));
        }
    }
}
