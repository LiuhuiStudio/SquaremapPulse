# SquaremapPulse

[![License: GPL-3.0-only](https://img.shields.io/badge/License-GPL--3.0--only-blue.svg)](LICENSE)
[![Paper](https://img.shields.io/badge/Paper-1.21.11-blue.svg)](https://papermc.io/)
[![Java](https://img.shields.io/badge/Java-21+-orange.svg)](https://adoptium.net/)
[![GitHub](https://img.shields.io/badge/GitHub-LiuhuiStudio%2FSquaremapPulse-black.svg)](https://github.com/LiuhuiStudio/SquaremapPulse)

> **Unofficial Notice:** SquaremapPulse is an unofficial dirty-chunk refresh bridge for **squaremap** — not affiliated with, endorsed by, or maintained by the authors of squaremap, FastAsyncWorldEdit, or AxiomPaper.

**Zero-lag Squaremap dirty-chunk refresh bridge for Paper `1.21.11` servers running FastAsyncWorldEdit (FAWE), AxiomPaper, or bulk world-editing plugins.**

Because FAWE and AxiomPaper write directly to chunk storage for maximum throughput, they bypass standard Bukkit block-change events — leaving Squaremap web tiles frozen on stale terrain until an administrator triggers an expensive full-world re-render.

**SquaremapPulse** (formerly `LiuhuiSquaremapBridge`, with full zero-breaking upgrade compatibility via `provides: [LiuhuiSquaremapBridge]`) bridges those edits straight into Squaremap's native `MapWorldInternal.chunkModified(ChunkCoordinate)` queue:

- **Chunk-level FAWE integration (zero per-block overhead):** Registers a lightweight `IBatchProcessor` post-processor on `EditSessionEvent` (`BEFORE_CHANGE`), covering `//set`, `//paste`, `//replace`, `//brush`, `//undo`, and `//redo` with exact touched chunk coordinates.
- **Dual-path AxiomPaper integration:** Transparently wraps `WorldExtension.pendingChunksToSend` (`ObservingLongSet`) with zero tick polling for all buffer edits (brushes, paste, fill, smooth, biome, undo/redo), and listens to `AxiomModifyWorldEvent` for single-block edits that bypass `sendChunk`.
- **2-stage confirmation debouncer:** Submits Stage-1 immediately and schedules a Stage-2 confirmation flush once `debounce-ms` elapses — preventing render storms during rapid strokes while guaranteeing the final edited state is never dropped.
- **Zero chunk-border shading seams:** Optionally marks the south neighbor chunk `(cx, cz + 1)` so Squaremap's north-south height shading stays seamless across modified chunk edges.
- **Externalized i18n (`en_US` default / `zh_CN` optional):** Shipped with clean English feedback out of the box (`lang: "en_US"` in `config.yml`), with externalized resource bundles under `lang/`.
- **Public static Java API & seamless legacy upgrade:** Keeps `net.liuhui.sqbridge.LiuhuiSquaremapBridgePlugin.markChunkDirty(...)` and `markPackedChunksDirty(...)` intact, automatically migrates `plugins/LiuhuiSquaremapBridge/config.yml` on first boot, and continues accepting legacy `/sqbridge` commands and permissions.

## Requirements

- **Server:** Paper `1.21.11` (Java `21+`)
- **Soft-dependencies (install what you use):**
  - `squaremap` (tested with `1.3.12`)
  - `FastAsyncWorldEdit` (tested with `2.16.3`) and/or `AxiomPaper` (tested with `6.0.1`)

## Installation

1. Download `SquaremapPulse-1.0.0.jar` from [GitHub Releases](https://github.com/LiuhuiStudio/SquaremapPulse/releases) and drop it into your server's `plugins/` folder alongside `squaremap` and `FastAsyncWorldEdit` / `AxiomPaper`.
2. Restart the server; hooks register automatically for whichever supported plugins are installed.
3. Run `/smpulse status` (or `/sqbridge status`) to verify live hooks and dirty-chunk counters.

## Configuration (`config.yml`)

```yaml
# Command feedback language: "en_US" (default) or "zh_CN"
lang: "en_US"

# Minimum interval before the same chunk is immediately re-submitted to Squaremap.
# Edits arriving within this window are queued for a 2nd-stage confirmation flush so
# fast brushes/pastes never drop their final state.
debounce-ms: 400

# How often (in ticks) the 2nd-stage deferred confirmation queue flushes into Squaremap.
requeue-flush-ticks: 20

# Also mark the chunk directly south (cx, cz + 1) so Squaremap height-shading does not leave
# a 1-pixel horizontal seam along modified chunk boundaries.
mark-south-neighbor: true

# Chunk radius around an Axiom single-block edit target (for SetBlockPacketListener, which
# bypasses WorldExtension.sendChunk). 1 = 3x3 chunks around target.
axiom-single-block-chunk-radius: 1

# Maximum chunks queued per /smpulse refresh <radius> (or /sqbridge refresh <radius>) invocation.
max-manual-refresh-radius: 32

# Print debug logs for hook registration and dirty marks.
debug-log: false
```

## Commands & Permissions

Primary command `/smpulse` and legacy `/sqbridge` are interchangeable.

| Command | Description | Permission | Default |
| :--- | :--- | :--- | :--- |
| `/smpulse status` | Show Squaremap/FAWE/Axiom hook status, dirty-chunk counters, and Squaremap pending queue sizes. | `squaremappulse.admin` (legacy `liuhui.sqbridge.admin` / `liuhuisqbridge.admin` accepted) | `op` |
| `/smpulse reload` | Reload `config.yml` and language settings at runtime. | `squaremappulse.admin` (legacy nodes accepted) | `op` |
| `/smpulse refresh [chunkRadius]` | Manually mark a square of chunks around you (or world spawn from console) dirty. | `squaremappulse.admin` (legacy nodes accepted) | `op` |

## Developer API

Any Paper plugin (including bulk world-generation and civil-infrastructure plugins) can mark modified chunks dirty directly:

```java
// Mark a single chunk dirty in Squaremap:
net.liuhui.sqbridge.LiuhuiSquaremapBridgePlugin.markChunkDirty(world, chunkX, chunkZ);

// Or submit a batch of ChunkPos-packed long keys:
net.liuhui.sqbridge.LiuhuiSquaremapBridgePlugin.markPackedChunksDirty(world.getName(), packedChunkKeys);
```

## Build from Source

Provide a Paper `1.21.11` server directory (containing `versions/1.21.11/paper-1.21.11.jar`, `libraries/`, and `plugins/` with `squaremap`, `FastAsyncWorldEdit`, and `AxiomPaper` JARs) via `PAPER_SERVER_DIR` (or override `SQUAREMAP_JAR`, `FAWE_JAR`, `AXIOM_JAR`, `JAVAC`, `JAVA21`):

```bash
PAPER_SERVER_DIR=/path/to/paper-1.21.11 python3 build.py
```

`build.py` compiles portably on Linux, macOS, and Windows with `--release 21 -Xlint:all,-path -Werror`, enforces Java 21 bytecode (`major <= 65`), runs the unit & concurrency self-test suite, and packages `build/SquaremapPulse-1.0.0.jar` with verbatim `LICENSE` and `META-INF/LICENSE`.

## Built for Modern Paper 1.21.11 City & Infrastructure Workflows

SquaremapPulse is maintained by **[Liuhui Studio (MrGratitudeMC)](https://github.com/LiuhuiStudio)** and integrates directly with our 3D civil-engineering stack for Paper `1.21.11`:

- **[ChunkSpan 3D (`LiuhuiInfra3D`)](https://mrgratitudemc.com/chunkspan/)** — In-game 3D highway, multi-level interchange, pier-smart bridge, tunnel, and TrainCarts rail voxel builder for Paper `1.21.11`, paired with a `$0` MIT Fabric 3D Cockpit ([`LiuhuiInfra3D-Fabric`](https://github.com/LiuhuiStudio/LiuhuiInfra3D-Fabric)) and optional GPL-3.0-only FAWE/WorldGuard SPI adapter ([`LiuhuiInfra3D-WE-Bridge`](https://github.com/LiuhuiStudio/LiuhuiInfra3D-WE-Bridge)). When SquaremapPulse is installed alongside ChunkSpan 3D, newly generated highways, bridges, and interchanges refresh cleanly on your Squaremap web map automatically.

## License & Corresponding Source (GPL-3.0-only §6(d))

Licensed under the **GNU General Public License v3.0 only (`GPL-3.0-only`)** ([LICENSE](LICENSE)) to maintain full license compatibility with FastAsyncWorldEdit (GPL-3.0) and squaremap (MIT).

- **Corresponding Source (GPL-3.0 §6(d)):** https://github.com/LiuhuiStudio/SquaremapPulse
- **Official Release Archives & Checksums:** https://github.com/LiuhuiStudio/SquaremapPulse/releases

## Disclaimer

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

---

*Built by [Liuhui Studio](https://github.com/LiuhuiStudio) · [Website](https://mrgratitudemc.com) · [Wiki (EN)](https://mrgratitudemc.com/wiki/squaremappulse/) · [中文教程](https://mrgratitudemc.com/zh/wiki/squaremappulse/) · [Support](mailto:support@mrgratitudemc.com)*
