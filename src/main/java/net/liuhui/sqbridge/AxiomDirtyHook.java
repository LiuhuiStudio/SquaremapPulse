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

import com.moulberry.axiom.WorldExtension;
import com.moulberry.axiom.event.AxiomModifyWorldEvent;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.Plugin;

/**
 * Hooks AxiomPaper 6.0.1 through two complementary paths:
 * <ol>
 *   <li>Wraps {@code WorldExtension.pendingChunksToSend} with {@link ObservingLongSet} so 100% of
 *       Axiom buffer operations (brushes, paste, fill, smooth, biome, magic select, undo/redo)
 *       report exact modified {@code (cx, cz)} chunk coordinates with zero tick polling.</li>
 *   <li>Listens to {@link AxiomModifyWorldEvent} to ensure newly-accessed worlds are wrapped AND
 *       marks a small debounced chunk radius around the player's target block for single-block /
 *       angel / replace-mode edits ({@code SetBlockPacketListener}) that bypass {@code sendChunk}.</li>
 * </ol>
 */
final class AxiomDirtyHook implements Listener {

    private final Plugin plugin;
    private final SquaremapDirtyNotifier notifier;
    private final Logger logger;
    private volatile int singleBlockChunkRadius;

    private Field pendingChunksField;
    private final Map<WorldExtension, ObservingLongSet> wrappedExtensions = new ConcurrentHashMap<>();
    private boolean enabled;

    AxiomDirtyHook(Plugin plugin, SquaremapDirtyNotifier notifier, Logger logger, int singleBlockChunkRadius) {
        this.plugin = plugin;
        this.notifier = notifier;
        this.logger = logger;
        this.singleBlockChunkRadius = Math.max(0, Math.min(4, singleBlockChunkRadius));
    }

    void setSingleBlockChunkRadius(int radius) {
        this.singleBlockChunkRadius = Math.max(0, Math.min(4, radius));
    }

    boolean enable() {
        if (enabled) return true;
        try {
            pendingChunksField = WorldExtension.class.getDeclaredField("pendingChunksToSend");
            pendingChunksField.setAccessible(true);
            Bukkit.getPluginManager().registerEvents(this, plugin);
            int wrapped = 0;
            for (World w : Bukkit.getWorlds()) {
                if (ensureWorldWrapped(w)) {
                    wrapped++;
                }
            }
            enabled = true;
            logger.info("[SquaremapPulse] Hooked AxiomPaper (wrapped " + wrapped
                    + " loaded worlds + AxiomModifyWorldEvent).");
            return true;
        } catch (Throwable t) {
            logger.warning("[SquaremapPulse] Failed to hook AxiomPaper: " + t.getMessage());
            return false;
        }
    }

    void disable() {
        if (!enabled) return;
        HandlerList.unregisterAll(this);
        for (Map.Entry<WorldExtension, ObservingLongSet> entry : wrappedExtensions.entrySet()) {
            try {
                if (pendingChunksField != null && pendingChunksField.get(entry.getKey()) == entry.getValue()) {
                    pendingChunksField.set(entry.getKey(), entry.getValue().unwrap());
                }
            } catch (Throwable ignored) {
            }
        }
        wrappedExtensions.clear();
        enabled = false;
    }

    boolean isEnabled() {
        return enabled;
    }

    int wrappedWorldCount() {
        return wrappedExtensions.size();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldLoad(WorldLoadEvent event) {
        ensureWorldWrapped(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAxiomModifyWorld(AxiomModifyWorldEvent event) {
        World world = event.getWorld();
        if (world == null) return;
        ensureWorldWrapped(world);

        int radius = this.singleBlockChunkRadius;
        Player player = event.getPlayer();
        if (player == null || !player.isOnline()) return;

        String worldName = world.getName();
        int centerCx = player.getLocation().getBlockX() >> 4;
        int centerCz = player.getLocation().getBlockZ() >> 4;

        try {
            Block target = player.getTargetBlockExact(64);
            if (target != null && target.getWorld().equals(world)) {
                centerCx = target.getX() >> 4;
                centerCz = target.getZ() >> 4;
            }
        } catch (Throwable ignored) {
        }

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                notifier.markChunkDirty(
                        worldName,
                        centerCx + dx,
                        centerCz + dz,
                        SquaremapDirtyNotifier.DirtySource.AXIOM_SINGLE);
            }
        }
    }

    private boolean ensureWorldWrapped(World world) {
        if (world == null || pendingChunksField == null) {
            return false;
        }
        try {
            Method getHandle = world.getClass().getMethod("getHandle");
            Object handleObj = getHandle.invoke(world);
            if (handleObj == null) {
                return false;
            }
            Method getExt = WorldExtension.class.getMethod("get", handleObj.getClass());
            Object extObj = getExt.invoke(null, handleObj);
            if (!(extObj instanceof WorldExtension ext)) {
                return false;
            }
            Object current = pendingChunksField.get(ext);
            if (current instanceof ObservingLongSet) {
                return true;
            }
            if (!(current instanceof LongSet originalSet)) {
                return false;
            }
            final String worldName = world.getName();
            ObservingLongSet wrapper = new ObservingLongSet(originalSet, packedChunkPos -> {
                int cx = SquaremapDirtyNotifier.unpackChunkX(packedChunkPos);
                int cz = SquaremapDirtyNotifier.unpackChunkZ(packedChunkPos);
                notifier.markChunkDirty(worldName, cx, cz, SquaremapDirtyNotifier.DirtySource.AXIOM_BUFFER);
            });
            pendingChunksField.set(ext, wrapper);
            wrappedExtensions.put(ext, wrapper);
            return true;
        } catch (Throwable t) {
            logger.warning("[SquaremapPulse] Could not wrap Axiom WorldExtension for "
                    + world.getName() + ": " + t.getMessage());
            return false;
        }
    }
}
