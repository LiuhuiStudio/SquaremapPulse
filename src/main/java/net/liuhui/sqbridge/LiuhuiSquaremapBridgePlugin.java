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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * SquaremapPulse (formerly LiuhuiSquaremapBridge): unofficial zero-lag dirty-chunk refresh bridge
 * feeding Squaremap 1.3.12's native {@code MapWorldInternal.chunkModified(ChunkCoordinate)} queue
 * from FAWE 2.16.3, AxiomPaper 6.0.1, LiuhuiInfra3D, and external callers.
 */
public final class LiuhuiSquaremapBridgePlugin extends JavaPlugin implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERM_PRIMARY = "squaremappulse.admin";
    private static final String ADMIN_PERM_LEGACY_DOT = "liuhui.sqbridge.admin";
    private static final String ADMIN_PERM_LEGACY_FLAT = "liuhuisqbridge.admin";
    private static final String LEGACY_DATA_DIR_NAME = "LiuhuiSquaremapBridge";

    private static volatile LiuhuiSquaremapBridgePlugin instance;

    private SquaremapRuntimeSink runtimeSink;
    private SquaremapDirtyNotifier notifier;
    private FaweDirtyHook faweHook;
    private AxiomDirtyHook axiomHook;
    private BukkitTask flushTask;
    private Messages messages = Messages.load(Messages.DEFAULT_LANG);

    private boolean squaremapAvailable;
    private int maxManualRefreshRadius = 32;

    @Override
    public void onEnable() {
        migrateLegacyConfigIfNeeded();
        saveDefaultConfig();
        instance = this;

        this.messages = Messages.load(getConfig().getString("lang", Messages.DEFAULT_LANG));
        long debounceMs = getConfig().getLong("debounce-ms", 400L);
        long flushTicks = Math.max(5L, getConfig().getLong("requeue-flush-ticks", 20L));
        boolean markSouth = getConfig().getBoolean("mark-south-neighbor", true);
        int axiomRadius = getConfig().getInt("axiom-single-block-chunk-radius", 1);
        this.maxManualRefreshRadius = Math.max(1, getConfig().getInt("max-manual-refresh-radius", 32));

        PluginManager pm = Bukkit.getPluginManager();
        this.squaremapAvailable = pm.isPluginEnabled("squaremap");

        this.runtimeSink = new SquaremapRuntimeSink();
        this.notifier = new SquaremapDirtyNotifier(runtimeSink, debounceMs, markSouth);

        if (pm.isPluginEnabled("FastAsyncWorldEdit") || pm.isPluginEnabled("WorldEdit")) {
            this.faweHook = new FaweDirtyHook(notifier, getLogger());
            this.faweHook.enable();
        }
        if (pm.isPluginEnabled("AxiomPaper")) {
            this.axiomHook = new AxiomDirtyHook(this, notifier, getLogger(), axiomRadius);
            this.axiomHook.enable();
        }

        this.flushTask = Bukkit.getScheduler().runTaskTimer(
                this, () -> notifier.flushDeferred(), flushTicks, flushTicks);

        PluginCommand cmd = getCommand("sqbridge");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }

        getLogger().info("[SquaremapPulse] Enabled v" + getPluginMeta().getVersion()
                + " (squaremap=" + squaremapAvailable
                + ", fawe=" + (faweHook != null && faweHook.isRegistered())
                + ", axiom=" + (axiomHook != null && axiomHook.isEnabled())
                + ", debounceMs=" + debounceMs
                + ", southNeighbor=" + markSouth + ")");
    }

    private void migrateLegacyConfigIfNeeded() {
        File dataFolder = getDataFolder();
        File targetConfig = new File(dataFolder, "config.yml");
        if (targetConfig.exists()) {
            return;
        }
        File pluginsDir = dataFolder.getParentFile();
        if (pluginsDir == null) {
            return;
        }
        File legacyConfig = new File(new File(pluginsDir, LEGACY_DATA_DIR_NAME), "config.yml");
        if (!legacyConfig.isFile()) {
            return;
        }
        try {
            Files.createDirectories(dataFolder.toPath());
            Files.copy(legacyConfig.toPath(), targetConfig.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
            getLogger().info("[SquaremapPulse] Migrated legacy config from "
                    + legacyConfig.getPath() + " to " + targetConfig.getPath());
        } catch (IOException e) {
            getLogger().warning("[SquaremapPulse] Failed to copy legacy config from "
                    + legacyConfig.getPath() + ": " + e.getMessage());
        }
    }

    private static boolean hasAdminPermission(CommandSender sender) {
        return sender.hasPermission(ADMIN_PERM_PRIMARY)
                || sender.hasPermission(ADMIN_PERM_LEGACY_DOT)
                || sender.hasPermission(ADMIN_PERM_LEGACY_FLAT);
    }

    @Override
    public void onDisable() {
        if (flushTask != null) {
            flushTask.cancel();
            flushTask = null;
        }
        if (notifier != null) {
            notifier.flushDeferred();
        }
        if (faweHook != null) {
            faweHook.disable();
            faweHook = null;
        }
        if (axiomHook != null) {
            axiomHook.disable();
            axiomHook = null;
        }
        instance = null;
    }

    /** Public static API for LiuhuiInfra3D or other custom plugins. */
    public static void markChunkDirty(World world, int cx, int cz) {
        LiuhuiSquaremapBridgePlugin plugin = instance;
        if (plugin != null && plugin.notifier != null && world != null) {
            plugin.notifier.markChunkDirty(
                    world.getName(), cx, cz, SquaremapDirtyNotifier.DirtySource.EXTERNAL);
        }
    }

    /** Public static API accepting {@link SquaremapDirtyNotifier#packChunk(int, int)} keys. */
    public static void markPackedChunksDirty(String worldName, Collection<Long> packedKeys) {
        LiuhuiSquaremapBridgePlugin plugin = instance;
        if (plugin != null && plugin.notifier != null) {
            plugin.notifier.markPackedChunksDirty(
                    worldName, packedKeys, SquaremapDirtyNotifier.DirtySource.INFRA3D);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!hasAdminPermission(sender)) {
            sender.sendMessage(messages.format("cmd.no_permission", "No permission."));
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase() : "status";
        switch (sub) {
            case "status" -> {
                Map<String, Long> stats = notifier.snapshotStats();
                Map<String, Integer> smCounts = runtimeSink.queryModifiedChunkCounts();
                String axiomState = (axiomHook != null && axiomHook.isEnabled())
                        ? ("true(" + axiomHook.wrappedWorldCount() + "w)")
                        : "false";
                sender.sendMessage(messages.format(
                        "cmd.status.hooks",
                        "[SquaremapPulse] squaremap={0} fawe={1} axiom={2}",
                        Bukkit.getPluginManager().isPluginEnabled("squaremap"),
                        (faweHook != null && faweHook.isRegistered()),
                        axiomState));
                sender.sendMessage(messages.format(
                        "cmd.status.stats",
                        "[SquaremapPulse] stats={0}",
                        stats));
                sender.sendMessage(messages.format(
                        "cmd.status.pending",
                        "[SquaremapPulse] squaremapPending={0}",
                        smCounts));
                return true;
            }
            case "reload" -> {
                reloadConfig();
                this.messages = Messages.load(getConfig().getString("lang", Messages.DEFAULT_LANG));
                long debounceMs = getConfig().getLong("debounce-ms", 400L);
                boolean markSouth = getConfig().getBoolean("mark-south-neighbor", true);
                int axiomRadius = getConfig().getInt("axiom-single-block-chunk-radius", 1);
                this.maxManualRefreshRadius = Math.max(1, getConfig().getInt("max-manual-refresh-radius", 32));
                notifier.configure(debounceMs, markSouth);
                if (axiomHook != null) {
                    axiomHook.setSingleBlockChunkRadius(axiomRadius);
                }
                sender.sendMessage(messages.format(
                        "cmd.reload.success",
                        "[SquaremapPulse] Reloaded (lang={0}, debounceMs={1}, southNeighbor={2}, axiomRadius={3}).",
                        messages.lang(), debounceMs, markSouth, axiomRadius));
                return true;
            }
            case "refresh" -> {
                World world;
                int centerCx = 0;
                int centerCz = 0;
                int radius = 4;
                if (args.length >= 2) {
                    try {
                        radius = Math.max(0, Math.min(maxManualRefreshRadius, Integer.parseInt(args[1])));
                    } catch (NumberFormatException e) {
                        sender.sendMessage(messages.format(
                                "cmd.refresh.invalid_radius", "Invalid radius: {0}", args[1]));
                        return true;
                    }
                }
                if (sender instanceof Player p) {
                    world = p.getWorld();
                    centerCx = p.getLocation().getBlockX() >> 4;
                    centerCz = p.getLocation().getBlockZ() >> 4;
                } else {
                    String wName = args.length >= 3 ? args[2] : (Bukkit.getWorlds().isEmpty() ? "" : Bukkit.getWorlds().get(0).getName());
                    world = Bukkit.getWorld(wName);
                    if (world == null) {
                        sender.sendMessage(messages.format(
                                "cmd.refresh.world_not_found", "World not found: {0}", wName));
                        return true;
                    }
                    centerCx = world.getSpawnLocation().getBlockX() >> 4;
                    centerCz = world.getSpawnLocation().getBlockZ() >> 4;
                }
                int count = 0;
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        notifier.markChunkDirty(
                                world.getName(),
                                centerCx + dx,
                                centerCz + dz,
                                SquaremapDirtyNotifier.DirtySource.MANUAL);
                        count++;
                    }
                }
                sender.sendMessage(messages.format(
                        "cmd.refresh.success",
                        "[SquaremapPulse] Marked {0} chunks dirty in {1} around ({2},{3}) r={4}.",
                        count, world.getName(), centerCx, centerCz, radius));
                return true;
            }
            default -> {
                sender.sendMessage(messages.format(
                        "cmd.usage", "Usage: /{0} <status|reload|refresh [chunkRadius]>", label));
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!hasAdminPermission(sender)) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return List.of("status", "reload", "refresh");
        }
        if (args.length == 2 && "refresh".equalsIgnoreCase(args[0])) {
            return List.of("2", "4", "8", "16");
        }
        return Collections.emptyList();
    }
}
