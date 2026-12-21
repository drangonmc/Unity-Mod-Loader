/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.capabilities;

import it.unimi.dsi.fastutil.longs.Long2ReferenceMap;
import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;


/**
 * Holder for capability listeners associated to a level.
 */
// For now, we don't invalidate the cache when the level is unloaded but the chunk unload events do not fire.
// This can be re-evaluated in the future.

public class CapabilityListenerHolder {
    /**
     * Map of chunk pos -> block pos -> listeners map.
     *
     * <p>We have a two-level map to efficiently invalidate entire chunks at once.
     */
    private final Long2ReferenceMap<Long2ReferenceMap<Set<ListenerReference>>> byChunkThenBlock = new Long2ReferenceOpenHashMap<>();
    /**
     * Reference queue for the listener references.
     * This allows us to listen to reference garbage collection, and remove empty entries from {@link #byChunkThenBlock}.
     */
    private final ReferenceQueue<ICapabilityInvalidationListener> queue = new ReferenceQueue<>();

    /**
     * Adds a listener.
     */
    public void addListener(BlockPos pos, ICapabilityInvalidationListener listener) {
        pos = pos.immutable();
        var chunkHolder = byChunkThenBlock.computeIfAbsent(ChunkPos.pack(pos), l -> new Long2ReferenceOpenHashMap<>());
        var listenersSet = chunkHolder.computeIfAbsent(pos.asLong(), l -> new ObjectOpenHashSet<>());

        var reference = new ListenerReference(queue, pos, listener);
        if (!listenersSet.add(reference)) {
            // Clear the reference immediately if it was a duplicate.
            reference.clear();
        }
    }

    /**
     * Invalidates listeners at a specific block position.
     */
    public void invalidatePos(BlockPos pos) {
        var chunk = byChunkThenBlock.get(ChunkPos.pack(pos));
        if (chunk == null) return;
        var detached = chunk.remove(pos.asLong());
        if (chunk.isEmpty()) byChunkThenBlock.remove(ChunkPos.pack(pos));
        if (detached != null) notifyDetached(detached);
    }

    public void invalidateChunk(ChunkPos chunkPos) {
        var detached = byChunkThenBlock.remove(chunkPos.pack());
        if (detached == null) return;
        var snapshot = new java.util.ArrayList<ListenerReference>();
        for (var set : detached.values()) snapshot.addAll(set);
        notifyDetached(snapshot);
    }

    // Detach the entire batch, including adjacent positions, before invoking user code.
    // A recursive invalidation sees new subscriptions only. Reattach retained and
    // unvisited listeners even if a callback throws.
    private void notifyDetached(java.util.Collection<ListenerReference> snapshot) {
        try {
            snapshot.removeIf(ref -> {
                var listener = ref.get();
                return listener == null || !listener.onInvalidate();
            });
        } finally {
            for (var ref : snapshot) {
                if (ref.get() == null) continue;
                var chunk = byChunkThenBlock.computeIfAbsent(ChunkPos.pack(ref.pos), k -> new Long2ReferenceOpenHashMap<>());
                var listeners = chunk.computeIfAbsent(ref.pos.asLong(), k -> new ObjectOpenHashSet<>());
                if (!listeners.add(ref)) ref.clear();
            }
        }
    }

    /**
     * Poll the reference queue, and remove garbage-collected listener references entries from {@link #byChunkThenBlock}.
     */
    public void clean() {
        while (true) {
            ListenerReference ref = (ListenerReference) queue.poll();
            if (ref == null)
                return;

            var chunkHolder = byChunkThenBlock.get(ChunkPos.pack(ref.pos));
            if (chunkHolder == null)
                continue;

            var set = chunkHolder.get(ref.pos.asLong());
            if (set == null)
                continue;
            // We might remove a different garbage-collected reference,
            // or we might remove nothing if the reference was already removed.
            // Because the hash codes will match, that is fine.
            boolean removed = set.remove(ref);

            if (removed && set.isEmpty()) {
                chunkHolder.remove(ref.pos.asLong());
                if (chunkHolder.isEmpty()) {
                    byChunkThenBlock.remove(ChunkPos.pack(ref.pos));
                }
            }
        }
    }

    private static class ListenerReference extends WeakReference<ICapabilityInvalidationListener> {
        private final BlockPos pos;
        private final int listenerHashCode;

        private ListenerReference(ReferenceQueue<ICapabilityInvalidationListener> queue, BlockPos pos, ICapabilityInvalidationListener listener) {
            super(listener, queue);
            this.pos = pos;
            this.listenerHashCode = System.identityHashCode(listener);
        }

        @Override
        public boolean equals(Object obj) {
            if (obj instanceof ListenerReference otherRef) {
                // Equivalent if the hash codes and the listeners match.
                // Use identity comparisons.
                return otherRef.listenerHashCode == listenerHashCode && otherRef.get() == get();
            } else {
                return false;
            }
        }

        @Override
        public int hashCode() {
            return listenerHashCode;
        }
    }
}
