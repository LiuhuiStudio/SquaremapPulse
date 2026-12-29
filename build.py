"""
Reproducible JDK 21 build, classfile-version audit (<=65), self-test runner,
and JAR packager for SquaremapPulse 1.0.0.
"""
from __future__ import annotations

import hashlib
import os
import pathlib
import shutil
import struct
import subprocess
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent
SERVER_DIR = pathlib.Path(os.environ.get("PAPER_SERVER_DIR", str(ROOT.parent / "test_1_21_11")))
PAPER_LIBS = SERVER_DIR / "libraries"
PAPER_SERVER_JAR = SERVER_DIR / "versions" / "1.21.11" / "paper-1.21.11.jar"
PAPER_API_JAR = PAPER_LIBS / "io" / "papermc" / "paper" / "paper-api" / "1.21.11-R0.1-SNAPSHOT" / "paper-api-1.21.11-R0.1-SNAPSHOT.jar"
FASTUTIL_JAR = PAPER_LIBS / "it" / "unimi" / "dsi" / "fastutil" / "8.5.18" / "fastutil-8.5.18.jar"
ADVENTURE_API_JAR = PAPER_LIBS / "net" / "kyori" / "adventure-api" / "4.26.1" / "adventure-api-4.26.1.jar"
ADVENTURE_KEY_JAR = PAPER_LIBS / "net" / "kyori" / "adventure-key" / "4.26.1" / "adventure-key-4.26.1.jar"
GUAVA_JAR = PAPER_LIBS / "com" / "google" / "guava" / "guava" / "33.5.0-jre" / "guava-33.5.0-jre.jar"
BUNGEE_CHAT_JAR = PAPER_LIBS / "net" / "md-5" / "bungeecord-chat" / "1.21-R0.2-deprecated+build.21" / "bungeecord-chat-1.21-R0.2-deprecated+build.21.jar"
EXAMINATION_API_JAR = PAPER_LIBS / "net" / "kyori" / "examination-api" / "1.3.0" / "examination-api-1.3.0.jar"

SQUAREMAP_JAR = pathlib.Path(os.environ.get("SQUAREMAP_JAR", str(SERVER_DIR / "plugins" / "squaremap-paper-mc1.21.11-1.3.12.jar")))
FAWE_JAR = pathlib.Path(os.environ.get("FAWE_JAR", str(SERVER_DIR / "plugins" / "FastAsyncWorldEdit-Paper-2.16.3.jar")))
AXIOM_JAR = pathlib.Path(os.environ.get("AXIOM_JAR", str(SERVER_DIR / "plugins" / "AxiomPaperPlugin-6.0.1-for-MC1.21.11.jar")))


def _detect_javac() -> str:
    env_val = os.environ.get("JAVAC")
    if env_val:
        return env_val
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidate = pathlib.Path(java_home) / "bin" / ("javac.exe" if os.name == "nt" else "javac")
        if candidate.is_file():
            return str(candidate)
    if os.name == "nt":
        java_root = pathlib.Path(r"C:\Program Files\Java")
        if java_root.is_dir():
            for d in sorted(java_root.glob("jdk-*"), reverse=True):
                c = d / "bin" / "javac.exe"
                if c.is_file():
                    return str(c)
    found = shutil.which("javac")
    if found:
        return found
    raise FileNotFoundError("Could not locate javac. Set JAVAC or JAVA_HOME.")


def _detect_java21() -> str:
    env_val = os.environ.get("JAVA21")
    if env_val:
        return env_val
    java_home = os.environ.get("JAVA_HOME")
    ext = ".exe" if os.name == "nt" else ""
    if java_home:
        candidate = pathlib.Path(java_home) / "bin" / f"java{ext}"
        if candidate.is_file():
            return str(candidate)
    for sib in sorted(ROOT.parent.glob("jdk21*")):
        for candidate in sib.rglob(f"java{ext}"):
            if candidate.is_file():
                return str(candidate)
    found = shutil.which("java")
    if found:
        return found
    raise FileNotFoundError("Could not locate Java 21 runtime. Set JAVA21 or add java to PATH.")


JAVAC = _detect_javac()
JAVA21 = _detect_java21()

BUILD_DIR = ROOT / "build"
MAIN_CLASSES = BUILD_DIR / "classes" / "main"
TEST_CLASSES = BUILD_DIR / "classes" / "test"
DIST_JAR = BUILD_DIR / "SquaremapPulse-1.0.0.jar"


def run(cmd: list[str]) -> None:
    print(">>", " ".join(str(c) for c in cmd))
    res = subprocess.run(cmd, check=False)
    if res.returncode != 0:
        sys.exit(res.returncode)


def sha256_of(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest().upper()


def main() -> None:
    if BUILD_DIR.exists():
        shutil.rmtree(BUILD_DIR)
    MAIN_CLASSES.mkdir(parents=True)
    TEST_CLASSES.mkdir(parents=True)

    cp = os.pathsep.join(
        str(p)
        for p in [
            PAPER_API_JAR,
            PAPER_SERVER_JAR,
            FASTUTIL_JAR,
            ADVENTURE_API_JAR,
            ADVENTURE_KEY_JAR,
            GUAVA_JAR,
            BUNGEE_CHAT_JAR,
            EXAMINATION_API_JAR,
            SQUAREMAP_JAR,
            FAWE_JAR,
            AXIOM_JAR,
        ]
    )

    main_sources = sorted(str(p) for p in (ROOT / "src" / "main" / "java").rglob("*.java"))
    run([
        JAVAC,
        "--release", "21",
        "-encoding", "UTF-8",
        "-Xlint:all,-path",
        "-Werror",
        "-cp", cp,
        "-d", str(MAIN_CLASSES),
        *main_sources,
    ])

    test_sources = sorted(str(p) for p in (ROOT / "src" / "test" / "java").rglob("*.java"))
    run([
        JAVAC,
        "--release", "21",
        "-encoding", "UTF-8",
        "-Xlint:all,-path",
        "-Werror",
        "-cp", os.pathsep.join([str(MAIN_CLASSES), cp]),
        "-d", str(TEST_CLASSES),
        *test_sources,
    ])

    # Audit classfile major version <= 65 (Java 21)
    for cls in list(MAIN_CLASSES.rglob("*.class")) + list(TEST_CLASSES.rglob("*.class")):
        data = cls.read_bytes()
        magic, _minor, major = struct.unpack(">IHH", data[:8])
        if magic != 0xCAFEBABE or major > 65:
            raise RuntimeError(f"Bad classfile version {major} in {cls}")

    # Run self-tests on Java 21 JRE (include resources on classpath for i18n bundle tests)
    res_dir = ROOT / "src" / "main" / "resources"
    run([
        JAVA21,
        "-Dfile.encoding=UTF-8",
        "-cp", os.pathsep.join([str(TEST_CLASSES), str(MAIN_CLASSES), str(res_dir), str(FASTUTIL_JAR)]),
        "net.liuhui.sqbridge.SquaremapBridgeSelfTest",
    ])

    # Package JAR
    license_file = ROOT / "LICENSE"
    if not license_file.is_file():
        raise FileNotFoundError(f"Missing required GPL-3.0 LICENSE file: {license_file}")
    with zipfile.ZipFile(DIST_JAR, "w", zipfile.ZIP_DEFLATED) as zf:
        for f in sorted(MAIN_CLASSES.rglob("*.class")):
            zf.write(f, f.relative_to(MAIN_CLASSES).as_posix())
        for f in sorted(res_dir.rglob("*")):
            if f.is_file():
                zf.write(f, f.relative_to(res_dir).as_posix())
        zf.write(license_file, "LICENSE")
        zf.write(license_file, "META-INF/LICENSE")

    print(f"BUILT {DIST_JAR} ({DIST_JAR.stat().st_size} B, SHA-256={sha256_of(DIST_JAR)})")


if __name__ == "__main__":
    main()
