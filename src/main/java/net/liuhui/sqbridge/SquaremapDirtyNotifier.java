/*
 * SquaremapPulse - Unofficial zero-lag Squaremap dirty-chunk refresh bridge
 * Copyright (C) 2026 Liuhui Studio / MrGratitudeMC
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License only (GPL-3.0-only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.liuhui.sqbridge;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * Thread-safe dirty-chunk debouncer with 2-stage confirmation requeue.
 *
 * <p>Stage 1: When a chunk is edited and hasn't been forwarded within {@code debounceMs}, it is
 * forwarded immediately to the {@link DirtySink} (Squaremap's {@code MapWorldInternal.chunkModified}).
 *
 * <p>Stage 2: If another edit touches the SAME chunk while inside {@code debounceMs}, it is recorded
 * in {@code deferredRequeue}. On the next {@link #flushDeferred()} tick (once {@code debounceMs} has
 * elapsed), it is forwarded again so Squaremap's background renderer NEVER misses the final state of
 * a multi-tick brush stroke or FAWE paste.
 */
public final class SquaremapDirtyNotifier {

    public enum DirtySource {
        FAWE,
        AXIOM_BUFFER,
        AXIOM_SINGLE,
        INFRA3D,
        MANUAL,
        EXTERNAL
    }

    @FunctionalInterface
    public interface DirtySink {
        /** Returns true if Squaremap accepted (or attempted to mark) the chunk for this world. */
        boolean markDirty(String worldName, int cx, int cz);
    }

    private final DirtySink sink;
    private final LongSupplier clockMs;
    private volatile long debounceMs;
    private volatile boolean markSouthNeighbor;

    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, Long>> lastMarkedByWorld =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<Long>> deferredByWorld =
            new ConcurrentHashMap<>();

    private final EnumMap<DirtySource, AtomicLong> sourceCounts = new EnumMap<>(DirtySource.class);
    private final AtomicLong forwardedCount = new AtomicLong();
    private final AtomicLong deferredQueuedCount = new AtomicLong();
    private final AtomicLong deferredFlushedCount = new AtomicLong();
    private final AtomicLong sinkMissCount = new AtomicLong();

    public SquaremapDirtyNotifier(DirtySink sink, long debounceMs, boolean markSouthNeighbor) {
        this(sink, System::currentTimeMillis, debounceMs, markSouthNeighbor);
    }

    public SquaremapDirtyNotifier(
            DirtySink sink,
            LongSupplier clockMs,
            long debounceMs,
            boolean markSouthNeighbor) {
        this.sink = sink;
        this.clockMs = clockMs;
        this.debounceMs = Math.max(0L, debounceMs);
        this.markSouthNeighbor = markSouthNeighbor;
        for (DirtySource s : DirtySource.values()) {
            sourceCounts.put(s, new AtomicLong());
        }
    }

    public void configure(long debounceMs, boolean markSouthNeighbor) {
        this.debounceMs = Math.max(0L, debounceMs);
        this.markSouthNeighbor = markSouthNeighbor;
    }

    public static long packChunk(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) | (((long) cz & 0xFFFFFFFFL) << 32);
    }

    public static int unpackChunkX(long key) {
        return (int) key;
    }

    public static int unpackChunkZ(long key) {
        return (int) (key >>> 32);
    }

    public void markChunkDirty(String worldName, int cx, int cz, DirtySource source) {
        if (worldName == null || worldName.isEmpty()) {
            return;
        }
        DirtySource src = source != null ? source : DirtySource.EXTERNAL;
        sourceCounts.get(src).incrementAndGet();
        markSingleInternal(worldName, cx, cz);
        if (markSouthNeighbor) {
            markSingleInternal(worldName, cx, cz + 1);
        }
    }

    public void markPackedChunksDirty(String worldName, Collection<Long> packedKeys, DirtySource source) {
        if (worldName == null || worldName.isEmpty() || packedKeys == null || packedKeys.isEmpty()) {
            return;
        }
        for (Long key : packedKeys) {
            if (key == null) continue;
            markChunkDirty(worldName, unpackChunkX(key), unpackChunkZ(key), source);
        }
    }

    private void markSingleInternal(String worldName, int cx, int cz) {
        long now = clockMs.getAsLong();
        long key = packChunk(cx, cz);
        long window = this.debounceMs;

        ConcurrentHashMap<Long, Long> worldTimes =
                lastMarkedByWorld.computeIfAbsent(worldName, k -> new ConcurrentHashMap<>());
        Long prev = worldTimes.get(key);
        if (prev != null && window > 0L && (now - prev) < window) {
            // Inside debounce window: queue for Stage-2 confirmation flush instead of dropping.
            Set<Long> deferred = deferredByWorld.computeIfAbsent(worldName, k -> ConcurrentHashMap.newKeySet());
            if (deferred.add(key)) {
                deferredQueuedCount.incrementAndGet();
            }
            return;
        }

        worldTimes.put(key, now);
        dispatchToSink(worldName, cx, cz);
    }

    /**
     * Flushes any Stage-2 deferred chunks whose debounce window has elapsed and prunes stale
     * timestamp entries to keep memory strictly bounded on long-running servers.
     */
    public int flushDeferred() {
        long now = clockMs.getAsLong();
        long window = this.debounceMs;
        int flushed = 0;

        for (Map.Entry<String, Set<Long>> entry : deferredByWorld.entrySet()) {
            String worldName = entry.getKey();
            Set<Long> deferred = entry.getValue();
            if (deferred.isEmpty()) continue;

            ConcurrentHashMap<Long, Long> worldTimes =
                    lastMarkedByWorld.computeIfAbsent(worldName, k -> new ConcurrentHashMap<>());

            for (Long key : deferred.toArray(new Long[0])) {
                Long last = worldTimes.get(key);
                if (last == null || (now - last) >= window) {
                    if (deferred.remove(key)) {
                        worldTimes.put(key, now);
                        dispatchToSink(worldName, unpackChunkX(key), unpackChunkZ(key));
                        deferredFlushedCount.incrementAndGet();
                        flushed++;
                    }
                }
            }
        }

        // Prune timestamps older than max(60s, debounceMs * 10) to avoid unbounded growth.
        long staleCutoff = now - Math.max(60_000L, window * 10L);
        for (ConcurrentHashMap<Long, Long> map : lastMarkedByWorld.values()) {
            if (map.size() > 4096) {
                map.entrySet().removeIf(e -> e.getValue() < staleCutoff);
            }
        }
        return flushed;
    }

    private void dispatchToSink(String worldName, int cx, int cz) {
        if (sink.markDirty(worldName, cx, cz)) {
            forwardedCount.incrementAndGet();
        } else {
            sinkMissCount.incrementAndGet();
        }
    }

    public Map<String, Long> snapshotStats() {
        Map<String, Long> out = new LinkedHashMap<>();
        for (DirtySource s : DirtySource.values()) {
            out.put("src." + s.name().toLowerCase(), sourceCounts.get(s).get());
        }
        out.put("forwarded", forwardedCount.get());
        out.put("deferredQueued", deferredQueuedCount.get());
        out.put("deferredFlushed", deferredFlushedCount.get());
        out.put("sinkMiss", sinkMissCount.get());
        long pendingDeferred = 0L;
        for (Set<Long> s : deferredByWorld.values()) {
            pendingDeferred += s.size();
        }
        out.put("pendingDeferred", pendingDeferred);
        return Collections.unmodifiableMap(out);
    }
}
