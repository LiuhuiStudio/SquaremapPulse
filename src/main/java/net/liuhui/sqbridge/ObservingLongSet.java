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

import it.unimi.dsi.fastutil.longs.AbstractLongSet;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSpliterator;
import java.util.Objects;
import java.util.function.LongConsumer;

/**
 * Transparent delegating wrapper around AxiomPaper's {@code WorldExtension.pendingChunksToSend}
 * {@link LongSet}. Intercepts every {@link #add(long)} call (packed via Minecraft's
 * {@code ChunkPos.asLong(cx, cz)}) and forwards the coordinates to a {@link LongConsumer} without
 * altering AxiomPaper's own iteration, clearing, or chunk-sending behavior.
 */
public final class ObservingLongSet extends AbstractLongSet {

    private final LongSet delegate;
    private final LongConsumer onAdd;

    public ObservingLongSet(LongSet delegate, LongConsumer onAdd) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.onAdd = Objects.requireNonNull(onAdd, "onAdd");
    }

    public LongSet unwrap() {
        return delegate;
    }

    @Override
    public boolean add(long k) {
        boolean changed = delegate.add(k);
        try {
            onAdd.accept(k);
        } catch (Throwable ignored) {
            // Never disrupt AxiomPaper's chunk-send pipeline.
        }
        return changed;
    }

    @Override
    public boolean remove(long k) {
        return delegate.remove(k);
    }

    @Override
    public boolean contains(long k) {
        return delegate.contains(k);
    }

    @Override
    public int size() {
        return delegate.size();
    }

    @Override
    public boolean isEmpty() {
        return delegate.isEmpty();
    }

    @Override
    public void clear() {
        delegate.clear();
    }

    @Override
    public LongIterator iterator() {
        return delegate.iterator();
    }

    @Override
    public LongSpliterator spliterator() {
        return delegate.spliterator();
    }

    @Override
    public long[] toLongArray() {
        return delegate.toLongArray();
    }
}
