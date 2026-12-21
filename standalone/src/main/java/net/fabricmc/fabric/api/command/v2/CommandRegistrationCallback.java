package net.fabricmc.fabric.api.command.v2;
import com.mojang.brigadier.CommandDispatcher;
import mc.unity.core.Events;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.commands.*;
public interface CommandRegistrationCallback {
    Event<CommandRegistrationCallback> EVENT = new mc.unity.adapter.fabric.LightEvent<CommandRegistrationCallback>(CommandRegistrationCallback.class,listeners->(dispatcher,context,environment)->listeners.forEach(cb->cb.register(dispatcher,context,environment))) {
        protected void attach(CommandRegistrationCallback cb) {
            Events.COMMANDS.listen(e -> cb.register(e.dispatcher(), e.context(), e.selection()));
        }
    };
    void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context,
        Commands.CommandSelection environment);
}
