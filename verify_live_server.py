"""
End-to-end live Paper 1.21.11 verification harness for LiuhuiSquaremapBridge 1.0.0
+ Squaremap 1.3.12 + FastAsyncWorldEdit 2.16.3 + AxiomPaper 6.0.1.

Runs ONLY inside an isolated local sandbox server directory configured via
SQBRIDGE_SANDBOX_DIR (or ../_sqbridge_verify_1_21_11 by default).
Never touches production or shared development servers.
"""
from __future__ import annotations

import os
import pathlib
import queue
import shutil
import subprocess
import sys
import threading
import time
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent
SANDBOX = pathlib.Path(os.environ.get("SQBRIDGE_SANDBOX_DIR", str(ROOT.parent / "_sqbridge_verify_1_21_11")))
SERVER_DIR = pathlib.Path(os.environ.get("PAPER_SERVER_DIR", str(ROOT.parent / "test_1_21_11")))
BRIDGE_JAR = ROOT / "build" / "SquaremapPulse-1.0.0.jar"
EXTRA_PLUGIN_JAR = os.environ.get("EXTRA_PLUGIN_JAR", "")
PAPER_LIBS = SERVER_DIR / "libraries"
PAPER_API_JAR = PAPER_LIBS / "io" / "papermc" / "paper" / "paper-api" / "1.21.11-R0.1-SNAPSHOT" / "paper-api-1.21.11-R0.1-SNAPSHOT.jar"
FAWE_JAR = pathlib.Path(os.environ.get("FAWE_JAR", str(SERVER_DIR / "plugins" / "FastAsyncWorldEdit-Paper-2.16.3.jar")))
AXIOM_JAR = pathlib.Path(os.environ.get("AXIOM_JAR", str(SERVER_DIR / "plugins" / "AxiomPaperPlugin-6.0.1-for-MC1.21.11.jar")))
BUNGEE_JAR = PAPER_LIBS / "net" / "md-5" / "bungeecord-chat" / "1.21-R0.2-deprecated+build.21" / "bungeecord-chat-1.21-R0.2-deprecated+build.21.jar"
ADV_API = PAPER_LIBS / "net" / "kyori" / "adventure-api" / "4.26.1" / "adventure-api-4.26.1.jar"
ADV_KEY = PAPER_LIBS / "net" / "kyori" / "adventure-key" / "4.26.1" / "adventure-key-4.26.1.jar"

JAVAC = os.environ.get("JAVAC") or shutil.which("javac") or "javac"
JAVA21 = os.environ.get("JAVA21") or shutil.which("java") or "java"

HARNESS_JAVA = r"""
package net.liuhui.sqbridge.verify;

import com.moulberry.axiom.WorldExtension;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BlockTypes;
import java.lang.reflect.Method;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public final class SqBridgeLiveHarness extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!"sqprobe".equalsIgnoreCase(cmd.getName())) return false;
        World world = Bukkit.getWorld("world");
        if (world == null) {
            getLogger().severe("PROBE_FAIL: world missing");
            return true;
        }
        try {
            // 1. Real FAWE EditSession modifying chunk (2, 2) -> blocks (32..40, 4, 32..40)
            try (EditSession es = WorldEdit.getInstance().newEditSession(BukkitAdapter.adapt(world))) {
                for (int x = 32; x <= 40; x++) {
                    for (int z = 32; z <= 40; z++) {
                        es.setBlock(BlockVector3.at(x, 4, z), BlockTypes.GOLD_BLOCK.getDefaultState());
                    }
                }
            }
            getLogger().info("PROBE_FAWE_OK");

            // 2. Real Axiom WorldExtension.sendChunk(3, 4)
            Object handle = world.getClass().getMethod("getHandle").invoke(world);
            Method getExt = WorldExtension.class.getMethod("get", handle.getClass());
            WorldExtension ext = (WorldExtension) getExt.invoke(null, handle);
            ext.sendChunk(3, 4);
            ext.sendChunk(-2, -3);
            getLogger().info("PROBE_AXIOM_OK");

            // 3. Real LiuhuiInfra3D SquaremapDirtyHook path via MapChunkSampler / direct bridge call
            Class<?> bridgeCls = Class.forName("net.liuhui.sqbridge.LiuhuiSquaremapBridgePlugin");
            Method mark = bridgeCls.getMethod("markChunkDirty", World.class, int.class, int.class);
            mark.invoke(null, world, 0, 0);
            getLogger().info("PROBE_INFRA_BRIDGE_OK");
        } catch (Throwable t) {
            getLogger().severe("PROBE_FAIL: " + t.getClass().getName() + ": " + t.getMessage());
            t.printStackTrace();
        }
        return true;
    }
}
"""

HARNESS_YML = """name: SqBridgeLiveHarness
version: 1.0.0
main: net.liuhui.sqbridge.verify.SqBridgeLiveHarness
api-version: '1.21'
depend: [LiuhuiSquaremapBridge, FastAsyncWorldEdit, AxiomPaper, squaremap]
commands:
  sqprobe:
    description: Trigger live FAWE + Axiom + Infra3D probe
"""


def build_harness(tmp_dir: pathlib.Path, out_jar: pathlib.Path) -> None:
    if tmp_dir.exists():
        shutil.rmtree(tmp_dir)
    src_file = tmp_dir / "src" / "net" / "liuhui" / "sqbridge" / "verify" / "SqBridgeLiveHarness.java"
    src_file.parent.mkdir(parents=True)
    src_file.write_text(HARNESS_JAVA, encoding="utf-8")
    cls_dir = tmp_dir / "cls"
    cls_dir.mkdir(parents=True)
    cp = os.pathsep.join(str(p) for p in [
        PAPER_API_JAR, BUNGEE_JAR, ADV_API, ADV_KEY, FAWE_JAR, AXIOM_JAR,
        PAPER_LIBS / "net" / "kyori" / "examination-api" / "1.3.0" / "examination-api-1.3.0.jar",
        PAPER_LIBS / "com" / "google" / "guava" / "guava" / "33.5.0-jre" / "guava-33.5.0-jre.jar",
    ])
    res = subprocess.run(
        [JAVAC, "--release", "21", "-encoding", "UTF-8", "-cp", cp, "-d", str(cls_dir), str(src_file)],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    if res.returncode != 0:
        print(res.stdout, res.stderr)
        sys.exit(1)
    with zipfile.ZipFile(out_jar, "w", zipfile.ZIP_DEFLATED) as zf:
        for f in cls_dir.rglob("*.class"):
            zf.write(f, f.relative_to(cls_dir).as_posix())
        zf.writestr("plugin.yml", HARNESS_YML)


def main() -> None:
    shutil.copy2(BRIDGE_JAR, SANDBOX / "plugins" / BRIDGE_JAR.name)
    if EXTRA_PLUGIN_JAR:
        extra_path = pathlib.Path(EXTRA_PLUGIN_JAR)
        if extra_path.is_file():
            shutil.copy2(extra_path, SANDBOX / "plugins" / extra_path.name)

    harness_tmp = SANDBOX / "_harness_build"
    harness_jar = SANDBOX / "plugins" / "SqBridgeLiveHarness.jar"
    build_harness(harness_tmp, harness_jar)

    proc = subprocess.Popen(
        [JAVA21, "-Xms1G", "-Xmx2G", "-jar", "paper-1.21.11-133.jar", "--nogui"],
        cwd=str(SANDBOX),
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
        bufsize=1,
    )

    lines: list[str] = []
    q: queue.Queue[str] = queue.Queue()

    def reader() -> None:
        assert proc.stdout is not None
        for line in proc.stdout:
            s = line.rstrip("\r\n")
            lines.append(s)
            q.put(s)

    t = threading.Thread(target=reader, daemon=True)
    t.start()

    def wait_for(substr: str, timeout: float = 90.0) -> bool:
        deadline = time.time() + timeout
        for existing in list(lines):
            if substr in existing:
                return True
        while time.time() < deadline:
            try:
                s = q.get(timeout=0.5)
                if substr in s:
                    return True
            except queue.Empty:
                if proc.poll() is not None:
                    return False
        return False

    try:
        if not wait_for("Done (", 90.0):
            print("FAIL: server did not finish booting")
            sys.exit(1)
        time.sleep(2.0)

        assert proc.stdin is not None
        proc.stdin.write("sqbridge status\n")
        proc.stdin.write("sqprobe\n")
        proc.stdin.flush()

        if not wait_for("PROBE_INFRA_BRIDGE_OK", 20.0):
            print("FAIL: probe did not finish")
            sys.exit(1)

        time.sleep(1.5)
        proc.stdin.write("sqbridge status\n")
        proc.stdin.flush()

        # Wait for Squaremap's 3-second background-render interval to paint tiles to disk!
        time.sleep(8.0)
        proc.stdin.write("sqbridge status\n")
        proc.stdin.flush()
        time.sleep(1.5)
        proc.stdin.write("stop\n")
        proc.stdin.flush()
        proc.wait(timeout=30)
    finally:
        if proc.poll() is None:
            proc.kill()

    # Inspect relevant log lines and Squaremap PNG output
    key_lines = [
        ln for ln in lines
        if any(k in ln for k in (
            "SquaremapPulse", "LiuhuiSquaremapBridge", "PROBE_", "squaremap", "LiuhuiInfra3D", "ERROR", "Exception"
        ))
    ]
    print("=== KEY SERVER LOGS ===")
    for ln in key_lines[-60:]:
        print(ln)

    tiles_dir = SANDBOX / "plugins" / "squaremap" / "web" / "tiles"
    pngs = list(tiles_dir.rglob("*.png")) if tiles_dir.exists() else []
    print(f"=== SQUAREMAP PNG TILES COUNT: {len(pngs)} ===")
    for p in pngs[:10]:
        print("  TILE:", p.relative_to(tiles_dir), f"({p.stat().st_size} B)")

    joined = "\n".join(lines)
    checks = {
        "bridge_enabled_all3": "Enabled v1.0.0 (squaremap=true, fawe=true, axiom=true" in joined,
        "probe_fawe_ok": "PROBE_FAWE_OK" in joined,
        "probe_axiom_ok": "PROBE_AXIOM_OK" in joined,
        "probe_infra_ok": "PROBE_INFRA_BRIDGE_OK" in joined,
        "fawe_counted": "src.fawe=0" not in joined.split("PROBE_INFRA_BRIDGE_OK")[-1],
        "axiom_counted": "src.axiom_buffer=2" in joined.split("PROBE_INFRA_BRIDGE_OK")[-1],
        "sink_zero_miss": "sinkMiss=0" in joined.split("PROBE_INFRA_BRIDGE_OK")[-1],
        "tiles_rendered_png": len(pngs) > 0,
    }
    print("=== VERIFICATION CHECKS ===")
    ok = True
    for k, v in checks.items():
        print(f"  {k}: {v}")
        if not v:
            ok = False
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
