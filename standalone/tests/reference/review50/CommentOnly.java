package net.neoforged.fml.config;

import com.electronwill.nightconfig.toml.TomlParser;
import java.io.StringReader;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.event.config.ModConfigEvent;

/** Keep the value unchanged while editing only comments; exercise the same reload method used by the watcher. */
public final class CommentOnly {
    public static void main(String[] args)throws Exception {
        var count=new AtomicInteger();
        var builder=new ModConfigSpec.Builder();
        var value=builder.comment("Default").defineInRange("value",41,1,99);
        var spec=builder.build();
        var cfg=new ModConfig("unity50",ModConfig.Type.COMMON,spec,"comment-only.toml",e->{
            if(e instanceof ModConfigEvent.Reloading)count.incrementAndGet();
        });
        cfg.load(Path.of(args[0]));
        for(String comment:new String[]{"# Default","", "# Rewritten without editing value"}){
            String text=comment+"\nvalue = 41\n";
            Files.writeString(cfg.getFullPath(),text);
            if(spec.isCorrect(new TomlParser().parse(new StringReader(text))) || !cfg.reload() || value.get()!=41)
                throw new AssertionError("Strict validation or live reload: "+comment);
        }
        if(count.get()!=3)throw new AssertionError("Reload count "+count);
        value.save();
        if(cfg.reload() || count.get()!=3)throw new AssertionError("Self save triggered an external reload");
        cfg.unload();
        System.out.println("PASS three comment-only edits; value remains 41; strict API rejects mismatched comments; self save produces no watcher callback");
    }
}
