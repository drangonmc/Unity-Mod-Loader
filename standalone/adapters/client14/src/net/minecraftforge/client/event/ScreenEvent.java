/* Includes LGPL-2.1-only Forge Init and Opening implementations. Copyright Forge Development LLC and contributors. */
package net.minecraftforge.client.event;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import java.util.*;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.common.util.HasResult;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.events.GuiEventListener;
import mc.unity.adapter.forge.CancelBus;
import mc.unity.adapter.forge.CommandBus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.RecordEvent;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;

public interface ScreenEvent {
    Screen getScreen();
    record Closing(Screen getScreen) implements ScreenEvent, RecordEvent {
        public static final EventBus<Closing> BUS = EventBus.create(Closing.class);

        public Closing {}
    }
    interface KeyInput extends ScreenEvent {
        
        KeyEvent getInfo();

        
        default int getKeyCode() {
            return getInfo().key();
        }

        
        default int getScanCode() {
            return getInfo().scancode();
        }

        
        default int getModifiers() {
            return getInfo().modifiers();
        }
    }
    sealed interface KeyPressed extends KeyInput {
        
        record Pre(Screen getScreen, KeyEvent getInfo) implements Cancellable, KeyPressed, RecordEvent {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            public Pre {}
        }

        
        record Post(Screen getScreen, KeyEvent getInfo) implements Cancellable, KeyPressed, RecordEvent {
            public static final CancellableEventBus<Post> BUS = CancellableEventBus.create(Post.class);

            public Post {}
        }
    }
    sealed interface KeyReleased extends KeyInput {
        
        record Pre(Screen getScreen, KeyEvent getInfo) implements Cancellable, KeyReleased, RecordEvent {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            public Pre {}
        }

        
        record Post(Screen getScreen, KeyEvent getInfo) implements Cancellable, KeyReleased, RecordEvent {
            public static final CancellableEventBus<Post> BUS = CancellableEventBus.create(Post.class);

            public Post {}
        }
    }
    sealed interface MouseDragged extends MouseInput {
        
        int getMouseButton();

        
        double getDragX();

        
        double getDragY();

        
        record Pre(
                Screen getScreen,
                double getMouseX,
                double getMouseY,
                int getMouseButton,
                double getDragX,
                double getDragY
        ) implements Cancellable, MouseDragged, RecordEvent {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            public Pre {}
        }

        
        record Post(
                Screen getScreen,
                double getMouseX,
                double getMouseY,
                int getMouseButton,
                double getDragX,
                double getDragY
        ) implements MouseDragged, RecordEvent {
            public static final EventBus<Post> BUS = EventBus.create(Post.class);

            public Post {}
        }
    }
    sealed interface MouseScrolled extends MouseInput {
        
        double getDeltaX();

        
        double getDeltaY();

        
        record Pre(Screen getScreen, double getMouseX, double getMouseY, double getDeltaX, double getDeltaY)
                implements Cancellable, MouseScrolled, RecordEvent {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            public Pre {}
        }

        
        record Post(Screen getScreen, double getMouseX, double getMouseY, double getDeltaX, double getDeltaY)
                implements MouseScrolled, RecordEvent {
            public static final EventBus<Post> BUS = EventBus.create(Post.class);

            public Post {}
        }
    }
    sealed interface MouseInput extends ScreenEvent {
        
        double getMouseX();

        
        double getMouseY();
    }

    
    sealed interface MouseButtonPressed extends MouseInput {
        
        MouseButtonEvent getInfo();

        
        default int getButton() {
            return getInfo().button();
        }

        
        record Pre(Screen getScreen, double getMouseX, double getMouseY, MouseButtonEvent getInfo)
                implements Cancellable, MouseButtonPressed, RecordEvent {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            public Pre {}
        }

        
        record Post(
                Screen getScreen,
                double getMouseX,
                double getMouseY,
                MouseButtonEvent getInfo,
                boolean wasHandled,
                Result.Holder resultHolder
        ) implements HasResult.Record, MouseButtonPressed, RecordEvent {
            public static final EventBus<Post> BUS = EventBus.create(Post.class);

            public Post {
            }

            
            public boolean wasHandled() {
                return wasHandled;
            }
        }
    }

    
    sealed interface MouseButtonReleased extends MouseInput {
        
        int getButton();

        
        record Pre(Screen getScreen, double getMouseX, double getMouseY, int getButton)
                implements Cancellable, MouseButtonReleased, RecordEvent {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            public Pre {}
        }

        
        record Post(
                Screen getScreen,
                double getMouseX,
                double getMouseY,
                int getButton,
                boolean wasHandled,
                Result.Holder resultHolder
        ) implements MouseButtonReleased, RecordEvent, HasResult.Record {
            public static final EventBus<Post> BUS = EventBus.create(Post.class);

            public Post(Screen screen, double mouseX, double mouseY, int button, boolean handled) {
                this(screen, mouseX, mouseY, button, handled, new Result.Holder());
            }

            
            public boolean wasHandled() {
                return wasHandled;
            }
        }
    }
    abstract sealed class Init extends MutableEvent implements ScreenEvent {
        private final Screen screen;

        private final Consumer<GuiEventListener> add;
        private final Consumer<GuiEventListener> remove;

        private final List<GuiEventListener> listenerList;

        
        protected Init(Screen screen, List<GuiEventListener> listenerList, Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
            this.screen = screen;
            this.listenerList = Collections.unmodifiableList(listenerList);
            this.add = add;
            this.remove = remove;
        }

        @Override
        public Screen getScreen() {
            return screen;
        }

        /**
         * {@return unmodifiable view of list of event listeners on the screen}
         */
        public List<GuiEventListener> getListenersList() {
            return listenerList;
        }

        /**
         * Adds the given {@link GuiEventListener} to the screen.
         *
         * @param listener the listener to add
         */
        public void addListener(GuiEventListener listener) {
            add.accept(listener);
        }

        /**
         * Removes the given {@link GuiEventListener} from the screen.
         *
         * @param listener the listener to remove
         */
        public void removeListener(GuiEventListener listener) {
            remove.accept(listener);
        }

        /**
         * Fired <b>before</b> the screen's overridable initialization method is fired.
         *
         * <p>This event is {@linkplain Cancellable cancellable}.
         * If the event is cancelled, the initialization method will not be called, and the widgets and children lists
         * will not be cleared.</p>
         *
         * <p>This event is fired on the {@linkplain MinecraftForge#EVENT_BUS main Forge event bus},
         * only on the {@linkplain LogicalSide#CLIENT logical client}.</p>
         */
        public static final class Pre extends Init implements Cancellable {
            public static final CancellableEventBus<Pre> BUS = CancellableEventBus.create(Pre.class);

            
            public Pre(Screen screen, List<GuiEventListener> list, Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
                super(screen, list, add, remove);
            }
        }

        /**
         * Fired <b>after</b> the screen's overridable initialization method is called.
         *
         * <p>This event is fired on the {@linkplain MinecraftForge#EVENT_BUS main Forge event bus},
         * only on the {@linkplain LogicalSide#CLIENT logical client}.</p>
         */
        public static final class Post extends Init {
            public static final EventBus<Post> BUS = EventBus.create(Post.class);

            
            public Post(Screen screen, List<GuiEventListener> list, Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
                super(screen, list, add, remove);
            }
        }
    }
    final class Opening extends MutableEvent implements Cancellable, ScreenEvent {
        public static final CancellableEventBus<Opening> BUS = CancellableEventBus.create(Opening.class);

        private final Screen screen;
        private final Screen currentScreen;
        private Screen newScreen;

        
        public Opening(Screen currentScreen, Screen screen) {
            this.screen = screen;
            this.currentScreen = currentScreen;
            this.newScreen = screen;
        }

        @Override
        public Screen getScreen() {
            return screen;
        }

        /**
         * Gets the currently open screen at the time of the event being fired.
         * <p>
         * May be null if no screen was open.
         */
        
        public Screen getCurrentScreen() {
            return currentScreen;
        }

        /**
         * @return The screen that will be opened if the event is not cancelled. May be null.
         */
        
        public Screen getNewScreen() {
            return newScreen;
        }

        /**
         * Sets the new screen to be opened if the event is not cancelled. May be null.
         */
        public void setNewScreen(Screen newScreen) {
            this.newScreen = newScreen;
        }
    }
    interface Render extends ScreenEvent {
        GuiGraphicsExtractor getGuiGraphics();
        int getMouseX(); int getMouseY(); float getPartialTick();
        record Pre(Screen getScreen,GuiGraphicsExtractor getGuiGraphics,int getMouseX,int getMouseY,float getPartialTick)
                implements Render,RecordEvent,Cancellable {
            public static final CancellableEventBus<Pre> BUS=new CancelBus<>(Pre.class);
        }
        record Post(Screen getScreen,GuiGraphicsExtractor getGuiGraphics,int getMouseX,int getMouseY,float getPartialTick)
                implements Render,RecordEvent {
            public static final EventBus<Post> BUS=new CommandBus<>();
        }
        static boolean listening(){return Pre.BUS.hasListeners() || Post.BUS.hasListeners() || mc.unity.client.ScreenInputs.renderListening();}
        static float partialTick(){return Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks();}
        static boolean before(Screen screen,GuiGraphicsExtractor graphics,int x,int y,float tick,float gameTick){
            graphics.pose().pushMatrix();
            try{
                boolean denied=Pre.BUS.hasListeners() && Pre.BUS.post(new Pre(screen,graphics,x,y,tick));
                return mc.unity.client.ScreenInputs.renderPre(screen,graphics,x,y,gameTick,denied);
            }catch(RuntimeException|Error failure){abort(graphics);throw failure;}
        }
        static void after(Screen screen,GuiGraphicsExtractor graphics,int x,int y,float tick,float gameTick){
            try{
                var bus=(CommandBus<Post>)Post.BUS;
                if(!bus.empty())bus.dispatch(new Post(screen,graphics,x,y,tick));
                mc.unity.client.ScreenInputs.renderPost(screen,graphics,x,y,gameTick);
            }finally{abort(graphics);}
        }
        static void abort(GuiGraphicsExtractor graphics){graphics.pose().popMatrix();}
        static void clear(){((CancelBus<?>)Pre.BUS).clear();((CommandBus<?>)Post.BUS).clear();}
    }
}
