"""Auto-detect Fabric Gradle vs Paper Maven for workspace/<Project> and run fast compile/package verification with compact error output and hard timeout.

@tool: project_verify
@scope: build-tooling
@summary: Auto-detect Fabric Gradle vs Paper Maven for workspace/<Project>, enforce a hard timeout, and filter build logs to compiler errors
@usage: <Project> [--package] [--timeout 120] [--max-lines 30]
@triggers: gradle build, maven package, compile check, verify build, mvn.cmd
"""
from __future__ import annotations

import argparse
import glob
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

DEFAULT_JDK = r"C:\Users\ajwer\.jdks\corretto-25.0.5.1"
DEFAULT_MVN = r"C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.1.1\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
DIAG_RE = re.compile(
    r"(\[ERROR\]|\berror:|\bFAILED\b|\bFAILURE\b|\bException\b|\bCaused by:|BUILD SUCCESS|BUILD FAILURE|^\s*\^\s*$)"
)


def find_repo_root() -> Path:
    here = Path(__file__).resolve()
    for parent in [here, *here.parents]:
        if (parent / "workspace").is_dir() and (parent / "instructions").is_dir():
            return parent
    return Path.cwd()


def resolve_project(raw: str) -> Path:
    cand = Path(raw)
    if cand.is_dir():
        return cand.resolve()
    root = find_repo_root()
    ws_cand = root / "workspace" / raw
    if ws_cand.is_dir():
        return ws_cand.resolve()
    raise FileNotFoundError(f"Project directory not found: '{raw}' (checked {ws_cand})")


def find_mvn() -> str:
    which = shutil.which("mvn.cmd") or shutil.which("mvn")
    if which:
        return which
    if Path(DEFAULT_MVN).is_file():
        return DEFAULT_MVN
    matches = sorted(glob.glob(r"C:\Program Files\JetBrains\IntelliJ IDEA*\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"))
    if matches:
        return matches[-1]
    raise FileNotFoundError("Could not locate mvn.cmd on PATH or under JetBrains IntelliJ IDEA.")


def kill_tree(pid: int) -> None:
    if os.name == "nt":
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(pid)], capture_output=True)
    else:
        try:
            os.kill(pid, 9)
        except OSError:
            pass


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="project_verify",
        description="Compile or package a workspace Gradle/Maven project (run with BypassSandbox: true on Windows).",
    )
    p.add_argument("project", help="Project name under workspace/ (e.g. MopoCrates) or directory path.")
    p.add_argument("--package", action="store_true", help="Build full JAR (gradle build / mvn package -DskipTests).")
    p.add_argument("--timeout", type=int, default=120, help="Hard timeout in seconds before killing tree (default: 120).")
    p.add_argument("--max-lines", type=int, default=30, help="Max filtered diagnostic lines to print (default: 30).")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    proj = resolve_project(args.project)
    env = os.environ.copy()
    jdk = env.get("JAVA_HOME") or (DEFAULT_JDK if Path(DEFAULT_JDK).is_dir() else "")
    if jdk:
        env["JAVA_HOME"] = jdk
        env["PATH"] = str(Path(jdk) / "bin") + os.pathsep + env.get("PATH", "")

    gradlew = proj / "gradlew.bat" if os.name == "nt" else proj / "gradlew"
    pom = proj / "pom.xml"
    if gradlew.is_file():
        kind = "gradle"
        if args.package:
            tasks = ["build"]
        elif (proj / "src" / "client").is_dir():
            tasks = ["compileJava", "compileClientJava"]
        else:
            tasks = ["compileJava"]
        cmd = [str(gradlew), "-p", str(proj), *tasks, "--no-daemon", "--console=plain"]
    elif pom.is_file():
        kind = "maven"
        mvn = find_mvn()
        goal = "package" if args.package else "test-compile"
        cmd = [mvn, "-B", "-f", str(pom), goal, "-DskipTests"]
    else:
        print(f"ERROR: Neither gradlew.bat nor pom.xml found in {proj}", file=sys.stderr)
        return 2

    t0 = time.monotonic()
    proc = subprocess.Popen(
        cmd,
        cwd=str(proj),
        env=env,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    try:
        out, _ = proc.communicate(timeout=max(5, args.timeout))
    except subprocess.TimeoutExpired:
        kill_tree(proc.pid)
        elapsed = time.monotonic() - t0
        print(
            f"TIMEOUT ({elapsed:.1f}s): Killed hung {kind} build for {proj.name}. "
            "Ensure run_command uses BypassSandbox: true on Windows.",
            file=sys.stderr,
        )
        return 124

    elapsed = time.monotonic() - t0
    lines = (out or "").splitlines()
    picked: list[str] = []
    for idx, line in enumerate(lines):
        if DIAG_RE.search(line):
            picked.append(line)
            if "error:" in line and idx + 1 < len(lines):
                picked.append(lines[idx + 1])
    if proc.returncode != 0 and not picked:
        picked = lines[-args.max_lines :]
    for line in picked[: args.max_lines]:
        print(line)
    if len(picked) > args.max_lines:
        print(f"... ({len(picked) - args.max_lines} more diagnostic lines omitted)")

    status = "OK" if proc.returncode == 0 else f"FAIL(exit={proc.returncode})"
    mode = "package" if args.package else "compile"
    print(f"[{status}] {proj.name} ({kind} {mode}, {elapsed:.1f}s)")
    return proc.returncode


if __name__ == "__main__":
    raise SystemExit(main())
