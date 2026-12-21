package net.fabricmc.fabric.api.resource.v1.reloader;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public abstract class SimpleReloadListener<T> implements PreparableReloadListener {
    protected abstract T prepare(SharedState state);
    protected abstract void apply(T data, SharedState state);

    @Override
    public final CompletableFuture<Void> reload(SharedState state, Executor prepareExecutor,
                                                PreparationBarrier barrier, Executor applyExecutor) {
        return CompletableFuture.supplyAsync(() -> prepare(state), prepareExecutor)
            .thenCompose(barrier::wait)
            .thenAcceptAsync(data -> apply(data, state), applyExecutor);
    }
}
