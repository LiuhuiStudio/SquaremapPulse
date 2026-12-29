# SquaremapPulse v1.0.0 — 5-Site Compliant Free Public Listing Copy

> **Publishing Rules (Mandatory)**
> - **Publish to 5 sites ONLY:** **GitHub**, **Modrinth**, **CurseForge**, **SpigotMC**, **MineBBS** (100% free, open-source, **GNU GPL-3.0**).
> - **DO NOT submit to PaperMC Hangar.**
> - **NO AI-generated gallery images.** Use real Squaremap before/after tile screenshots or live console `/smpulse status` captures only.
> - **SpigotMC link hygiene:** NEVER include BuiltByBit, Voxel, Modrinth, or CurseForge links in the SpigotMC listing or footer.
> - **NO 404 placeholder URLs:** Every URL below is live and verified (`https://github.com/LiuhuiStudio/SquaremapPulse`, `https://github.com/LiuhuiStudio`, `https://mrgratitudemc.com`).
> - **GPL-3.0 §6(d) Compliance:** Every distribution channel MUST link directly to the Corresponding Source repository: `https://github.com/LiuhuiStudio/SquaremapPulse`.

---

## Core English Body (Shared Across GitHub / Modrinth / CurseForge / SpigotMC)

### Short Summary (Tagline)
Unofficial zero-lag Squaremap 1.3.12 dirty-chunk refresh bridge for FAWE, AxiomPaper, and bulk world editors on Paper 1.21.11 — no full-map re-renders needed.

### Full Description

> **Unofficial Bridge Notice:** SquaremapPulse is an unofficial dirty-chunk refresh bridge for **squaremap**, not affiliated with or endorsed by the authors of squaremap, FastAsyncWorldEdit, or AxiomPaper.

**The Problem**
FastAsyncWorldEdit (FAWE) and AxiomPaper bypass standard Bukkit block events for speed. As a result, edits made with `//set`, `//paste`, `//brush`, or Axiom tools do not trigger Squaremap updates until an administrator runs a slow full-world render.

**How SquaremapPulse Fixes It**
SquaremapPulse feeds exact modified chunk coordinates straight into Squaremap's native `MapWorldInternal.chunkModified(ChunkCoordinate)` queue:
- **Chunk-level FAWE integration:** Hooks `EditSessionEvent` (`BEFORE_CHANGE`) with a lightweight `IBatchProcessor` post-processor — zero per-block overhead across `//set`, `//paste`, `//replace`, `//brush`, `//undo`, and `//redo`.
- **Dual-path AxiomPaper integration:** Transparently wraps `WorldExtension.pendingChunksToSend` (`ObservingLongSet`) with zero tick polling for all buffer edits, plus listens to `AxiomModifyWorldEvent` for single-block edits that bypass `sendChunk`.
- **2-stage confirmation debouncer:** Immediately queues first edits and schedules a Stage-2 confirmation flush after `debounce-ms` so rapid brushwork never spams Squaremap and never drops its final block state.
- **No 1-pixel chunk-edge shading seams:** Optionally marks the south neighbor chunk `(cx, cz + 1)` so Squaremap's height-shading stays seamless across chunk boundaries.
- **Zero-breaking upgrade & public Java API:** Declares `provides: [LiuhuiSquaremapBridge]`, migrates existing `plugins/LiuhuiSquaremapBridge/config.yml` automatically, and keeps `net.liuhui.sqbridge.LiuhuiSquaremapBridgePlugin.markChunkDirty(...)` & `markPackedChunksDirty(...)` intact.

### Requirements
- Paper `1.21.11` (Java 21+)
- `squaremap` (tested on `1.3.12`)
- `FastAsyncWorldEdit` (`2.16.3+`) and/or `AxiomPaper` (`6.0.1+`)

### Commands & Permissions
- `/smpulse status` (alias `/sqbridge status`) — Show hook status, per-source counters, and Squaremap pending queue sizes
- `/smpulse reload` (alias `/sqbridge reload`) — Reload `config.yml` live
- `/smpulse refresh [chunkRadius]` (alias `/sqbridge refresh [chunkRadius]`) — Manually mark chunks around you (or world spawn from console) for re-rendering
- Permission: `squaremappulse.admin` (default `op`; legacy `liuhui.sqbridge.admin` and `liuhuisqbridge.admin` are also accepted)

### License & Corresponding Source (GPL-3.0 §6(d))
100% free and open-source under the **GNU General Public License v3.0 (GPL-3.0)** (compatible with FAWE's GPL-3.0 license).
- **Corresponding Source:** https://github.com/LiuhuiStudio/SquaremapPulse

### Disclaimer
NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

---

## Per-Platform Compliant Metadata & Footers (5 Sites)

### 1. GitHub Releases
- **Repository:** `https://github.com/LiuhuiStudio/SquaremapPulse`
- **Release Artifact:** `SquaremapPulse-1.0.0.jar`
- **License Tag:** `GPL-3.0`
- **Footer:**
```markdown
---
*SquaremapPulse — Built by MrGratitudeMC / Liuhui Studio · [Website](https://mrgratitudemc.com) · [GitHub](https://github.com/LiuhuiStudio)*
*Corresponding Source (GPL-3.0 §6(d)): https://github.com/LiuhuiStudio/SquaremapPulse*
*NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.*
```

### 2. Modrinth
- **Project Name:** `SquaremapPulse`
- **Category:** `Utility`, `World Management` | **Loader:** `Paper` | **Game Version:** `1.21.11` | **License:** `GPL-3.0-only`
- **Source URL:** `https://github.com/LiuhuiStudio/SquaremapPulse`
- **Issues URL:** `https://github.com/LiuhuiStudio/SquaremapPulse/issues`
- **Gallery Policy:** Real Squaremap tile before/after screenshots or console `/smpulse status` screenshots only (no AI images).
- **Footer:**
```markdown
---
*Unofficial dirty-chunk refresh bridge for squaremap. Corresponding Source (GPL-3.0 §6(d)): [GitHub](https://github.com/LiuhuiStudio/SquaremapPulse).*
*Built by MrGratitudeMC / Liuhui Studio · [Website](https://mrgratitudemc.com) · [GitHub Profile](https://github.com/LiuhuiStudio)*
*NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.*
```

### 3. CurseForge
- **Project Name:** `SquaremapPulse`
- **Category:** `Server Utility` | **Loader:** `Paper` | **Game Version:** `1.21.11` | **License:** `GNU General Public License version 3 (GPLv3)`
- **Source URL:** `https://github.com/LiuhuiStudio/SquaremapPulse`
- **Gallery Policy:** Real in-game / web-map / console screenshots only (no AI images).
- **Footer:**
```markdown
---
*Unofficial dirty-chunk refresh bridge for squaremap. Corresponding Source (GPL-3.0 §6(d)): https://github.com/LiuhuiStudio/SquaremapPulse*
*Built by MrGratitudeMC / Liuhui Studio · Website: https://mrgratitudemc.com · GitHub: https://github.com/LiuhuiStudio*
*NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.*
```

### 4. SpigotMC (Strict Zero-Competitor-Link Footer)
- **Resource Title:** `SquaremapPulse — Unofficial Squaremap Dirty-Chunk Bridge (FAWE & AxiomPaper)`
- **Category:** `Tools and Utilities` | **Native Version:** `1.21` | **Supported:** `Paper 1.21.11`
- **Source Code Field:** `https://github.com/LiuhuiStudio/SquaremapPulse`
- **Link Compliance Check:** Contains **ZERO** links to Modrinth, CurseForge, BuiltByBit, Voxel, or Hangar.
- **Footer (BBCode / Markdown safe):**
```text
Unofficial dirty-chunk refresh bridge for squaremap. Licensed under GNU GPL-3.0.
Corresponding Source (GPL-3.0 §6(d)): https://github.com/LiuhuiStudio/SquaremapPulse
Author: MrGratitudeMC / Liuhui Studio | Website: https://mrgratitudemc.com | GitHub: https://github.com/LiuhuiStudio
NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
```

### 5. MineBBS（中文发布文案与合规页脚）

#### 标题建议
`[工具][1.21.11][Paper] SquaremapPulse v1.0.0 — 非官方 Squaremap 脏区块增量刷新桥接（FAWE / AxiomPaper 零卡顿同步）`

#### 一句话简介
Paper 1.21.11 专用非官方 Squaremap 增量刷新桥接插件：自动同步 FAWE 与 AxiomPaper 建筑修改到 Squaremap 网页地图，两段式防抖零掉帧，彻底告别整图重渲染。

#### 正文介绍

> **非官方声明：** SquaremapPulse 是面向 **squaremap** 的非官方增量刷新桥接插件，与 squaremap、FastAsyncWorldEdit 及 AxiomPaper 原作者无隶属或背书关系。

建筑服使用 **FastAsyncWorldEdit（FAWE）** 或 **AxiomPaper** 大规模施工时，由于这两款工具绕过了原生 Bukkit 方块事件，Squaremap 网页地图往往不会自动刷新，只能手动整图重新渲染。

**SquaremapPulse**（原 `LiuhuiSquaremapBridge`，内置旧配置目录自动迁移与旧指令兼容）将修改过的精确区块坐标直接送入 Squaremap 原生 `MapWorldInternal.chunkModified` 增量队列：
- **FAWE 区块级后处理**：基于 `EditSessionEvent` 挂载区块级 `IBatchProcessor`，零逐方块开销，完整支持 `//set`、`//paste`、`//replace`、`//brush`、`//undo`、`//redo`。
- **AxiomPaper 双路捕获**：无侵入包装 `WorldExtension.pendingChunksToSend`（零 tick 轮询捕获笔刷/粘贴/填充/平滑/群系/撤销重做），并配合 `AxiomModifyWorldEvent` 兜底单方块修改。
- **两段式防抖确认**：首改立即入队，防抖窗口内的连续修改自动进入二段确认刷新队列，既防渲染风暴，也绝不丢失最后一笔的最终方块状态。
- **消除区块边界 1 像素阴影缝**：默认自动补标正南邻块 `(cx, cz + 1)`，避免 Squaremap 高度阴影出现拼接断层。
- **开放静态 Java API**：保留 `net.liuhui.sqbridge.LiuhuiSquaremapBridgePlugin` 静态接口，方便其他建筑插件调用。

#### 环境要求
- Paper `1.21.11`（Java 21+）
- `squaremap`（已测 `1.3.12`）
- `FastAsyncWorldEdit`（已测 `2.16.3`）和/或 `AxiomPaper`（已测 `6.0.1`）

#### 指令与权限
- `/smpulse status`（别名 `/sqbridge status`）— 查看挂钩状态、统计计数与 Squaremap 待渲染队列
- `/smpulse reload`（别名 `/sqbridge reload`）— 热重载配置文件
- `/smpulse refresh [chunkRadius]`（别名 `/sqbridge refresh [chunkRadius]`）— 手动标记指定半径区块重渲染
- 权限节点：`squaremappulse.admin`（默认 OP，兼容旧节点 `liuhui.sqbridge.admin` / `liuhuisqbridge.admin`）

#### 图集与开源合规提示
- 仅使用真实 Squaremap 前后刷新截图或控制台 `/smpulse status` 实拍图（禁用 AI 生成图）。
- 本项目 100% 免费开源，基于 **GNU General Public License v3.0 (GPL-3.0)** 发布（与 FAWE GPL-3.0 协议完全兼容）。

#### MineBBS 中文页脚
```markdown
---
**作者与源码：** MrGratitudeMC / 流辉工坊（Liuhui Studio）
**GPL-3.0 §6(d) 对应源码仓库：** https://github.com/LiuhuiStudio/SquaremapPulse
**开发者主页：** [GitHub](https://github.com/LiuhuiStudio) · [官方网站](https://mrgratitudemc.com)
**免责声明：** 本插件为非官方 Minecraft 服务端工具，未经 Mojang 或 Microsoft 批准或与其关联（NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.）。
```
