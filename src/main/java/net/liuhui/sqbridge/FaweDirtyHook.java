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

import com.fastasyncworldedit.core.extent.processor.ProcessorScope;
import com.fastasyncworldedit.core.queue.IBatchProcessor;
import com.fastasyncworldedit.core.queue.IChunk;
import com.fastasyncworldedit.core.queue.IChunkGet;
import com.fastasyncworldedit.core.queue.IChunkSet;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.extent.Extent;
import com.sk89q.worldedit.util.eventbus.EventHandler;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.logging.Logger;

/**
 * Zero-per-block-overhead FAWE 2.16.3 hook: attaches a chunk-level {@link IBatchProcessor}
 * post-processor on {@link EditSessionEvent} ({@link EditSession.Stage#BEFORE_CHANGE}) so every
 * FAWE commit ({@code //set}, {@code //paste}, {@code //replace}, {@code //brush}, {@code //undo},
 * {@code //redo}) marks each flushed chunk dirty in Squaremap.
 */
final class FaweDirtyHook {

    private final SquaremapDirtyNotifier notifier;
    private final Logger logger;
    private boolean registered;

    FaweDirtyHook(SquaremapDirtyNotifier notifier, Logger logger) {
        this.notifier = notifier;
        this.logger = logger;
    }

    boolean enable() {
        if (registered) return true;
        try {
            WorldEdit.getInstance().getEventBus().register(this);
            registered = true;
            logger.info("[SquaremapPulse] Hooked FAWE/WorldEdit EditSessionEvent (chunk-level post-processor).");
            return true;
        } catch (Throwable t) {
            logger.warning("[SquaremapPulse] Failed to hook FAWE: " + t.getMessage());
            return false;
        }
    }

    void disable() {
        if (!registered) return;
        try {
            WorldEdit.getInstance().getEventBus().unregister(this);
        } catch (Throwable ignored) {
        } finally {
            registered = false;
        }
    }

    boolean isRegistered() {
        return registered;
    }

    @Subscribe(priority = EventHandler.Priority.NORMAL)
    public void onEditSession(EditSessionEvent event) {
        if (event == null || event.getStage() != EditSession.Stage.BEFORE_CHANGE) {
            return;
        }
        com.sk89q.worldedit.world.World weWorld = event.getWorld();
        if (weWorld == null) {
            return;
        }
        String worldName = weWorld.getName();
        if (worldName == null || worldName.isEmpty()) {
            return;
        }
        Extent extent = event.getExtent();
        if (extent == null) {
            return;
        }
        event.setExtent(extent.addPostProcessor(new FaweChunkDirtyProcessor(worldName, notifier)));
    }

    private static final class FaweChunkDirtyProcessor implements IBatchProcessor {
        private final String worldName;
        private final SquaremapDirtyNotifier notifier;

        FaweChunkDirtyProcessor(String worldName, SquaremapDirtyNotifier notifier) {
            this.worldName = worldName;
            this.notifier = notifier;
        }

        @Override
        public IChunkSet processSet(IChunk chunk, IChunkGet get, IChunkSet set) {
            return set;
        }

        @Override
        public Future<?> postProcessSet(IChunk chunk, IChunkGet get, IChunkSet set) {
            if (chunk != null) {
                notifier.markChunkDirty(
                        worldName, chunk.getX(), chunk.getZ(), SquaremapDirtyNotifier.DirtySource.FAWE);
            }
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void postProcess(IChunk chunk, IChunkGet get, IChunkSet set) {
            postProcessSet(chunk, get, set);
        }

        @Override
        public Extent construct(Extent child) {
            return child;
        }

        @Override
        public ProcessorScope getScope() {
            return ProcessorScope.READING_BLOCKS;
        }
    }
}
