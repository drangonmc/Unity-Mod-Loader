package mc.unity.adapter.neoforge;

import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;

public final class Commands60 {
    public static ParseResults<CommandSourceStack> before(ParseResults<CommandSourceStack> parsed,String command) {
        if(!NeoBus.clientEvent(CommandEvent.class))return parsed;
        var event=NeoForge.EVENT_BUS.post(new CommandEvent(parsed));
        if(!event.isCanceled())return java.util.Objects.requireNonNull(event.getParseResults());
        if(event.getException()!=null){
            parsed.getContext().getSource().sendFailure(Component.literal(Util.describeError(event.getException())));
            com.mojang.logging.LogUtils.getLogger().error("Command /{} was cancelled with an exception",command,event.getException());
        }
        return null;
    }
}
