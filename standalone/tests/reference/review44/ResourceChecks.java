import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.jar.*;
import mc.unity.adapter.common.FmlDescriptor;
import mc.unity.core.ResourceCallbacks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerFunctionLibrary;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;

public class ResourceChecks {
    static Identifier id(String key) { return Identifier.parse(key); }
    public static void main(String[] args) throws Exception {
        var type = PackType.SERVER_DATA;
        var functions = new ServerFunctionLibrary(null, null);
        PreparableReloadListener early = (s,p,b,a) -> CompletableFuture.completedFuture(null);
        PreparableReloadListener late = (s,p,b,a) -> CompletableFuture.completedFuture(null);
        var left = id("qa:early");
        var right = id("qa:late");
        var virtual = id("other:optional_phase");
        ResourceCallbacks.register(type, right, late);
        ResourceCallbacks.register(type, left, early);
        ResourceCallbacks.order(type, left, virtual);
        ResourceCallbacks.order(type, virtual, id("minecraft:functions"));
        ResourceCallbacks.order(type, id("fabric:after_vanilla"), right);
        if (!ResourceCallbacks.append(List.of(functions), type).equals(List.of(early,functions,late)))
            throw new AssertionError("Vanilla and virtual phase ordering");
        ResourceCallbacks.order(type, right, left);
        try {
            ResourceCallbacks.append(List.of(functions), type);
            throw new AssertionError("An ordering cycle was accepted");
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains("cycle")) throw expected;
        } finally { ResourceCallbacks.clear(); }
        Path jar = Files.createTempFile("unity-metadata", ".jar");
        try {
            try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
                out.putNextEntry(new JarEntry("META-INF/neoforge.mods.toml"));
                out.write("issueTrackerURL = '   '\n".getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
            try (var file = new JarFile(jar.toFile())) {
                if (FmlDescriptor.issueTracker(file,true) != null || ModFileInfo.url("  ") != null ||
                    !ModFileInfo.url(" https://example.org/ ").getHost().equals("example.org"))
                    throw new AssertionError("Optional metadata URL");
            }
        } finally { Files.deleteIfExists(jar); }
        System.out.println("PASS vanilla/virtual reload ordering, cycle rejection and blank metadata URLs");
    }
}
