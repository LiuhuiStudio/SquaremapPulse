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

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.World;
import xyz.jpenilla.squaremap.api.BukkitAdapter;
import xyz.jpenilla.squaremap.api.MapWorld;
import xyz.jpenilla.squaremap.api.Squaremap;
import xyz.jpenilla.squaremap.api.SquaremapProvider;
import xyz.jpenilla.squaremap.common.data.ChunkCoordinate;
import xyz.jpenilla.squaremap.common.data.MapWorldInternal;

/**
 * Runtime sink forwarding dirty chunks into Squaremap 1.3.12's thread-safe
 * {@link MapWorldInternal#chunkModified(ChunkCoordinate)} queue.
 */
final class SquaremapRuntimeSink implements SquaremapDirtyNotifier.DirtySink {

    private static volatile Field modifiedChunksField;

    @Override
    public boolean markDirty(String worldName, int cx, int cz) {
        try {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                return false;
            }
            Squaremap api = SquaremapProvider.get();
            Optional<MapWorld> opt = api.getWorldIfEnabled(BukkitAdapter.worldIdentifier(world));
            if (opt.isEmpty()) {
                return false;
            }
            MapWorld mapWorld = opt.get();
            if (mapWorld instanceof MapWorldInternal internal) {
                internal.chunkModified(new ChunkCoordinate(cx, cz));
                return true;
            }
            return false;
        } catch (IllegalStateException | NoClassDefFoundError ignored) {
            return false;
        }
    }

    Map<String, Integer> queryModifiedChunkCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        try {
            Squaremap api = SquaremapProvider.get();
            Field f = resolveModifiedChunksField();
            for (MapWorld mw : api.mapWorlds()) {
                int size = -1;
                if (mw instanceof MapWorldInternal internal && f != null) {
                    Object setObj = f.get(internal);
                    if (setObj instanceof java.util.Collection<?> col) {
                        size = col.size();
                    }
                }
                counts.put(mw.identifier().asString(), size);
            }
        } catch (Throwable ignored) {
            // Squaremap not loaded or disabled.
        }
        return counts;
    }

    private static Field resolveModifiedChunksField() {
        Field f = modifiedChunksField;
        if (f != null) {
            return f;
        }
        try {
            Field found = MapWorldInternal.class.getDeclaredField("modifiedChunks");
            found.setAccessible(true);
            modifiedChunksField = found;
            return found;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
