"""Shared workspace paths and local tool discovery."""
from __future__ import annotations

import os
import shutil
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parent.parent
INSTRUCTIONS_DIR = SCRIPTS_DIR.parent
ROOT_DIR = INSTRUCTIONS_DIR.parent
WORKSPACE_DIR = ROOT_DIR / "workspace"
RULES_DIR = INSTRUCTIONS_DIR / "rules"
DOCS_DIR = INSTRUCTIONS_DIR / "docs"
SKILLS_DIR = INSTRUCTIONS_DIR / "skills"
CACHE_DIR = SCRIPTS_DIR / ".cache"
API_DB_PATH = CACHE_DIR / "api_index.db"
TOOLS_DIR = SCRIPTS_DIR / "tools"
TOOLS_REGISTRY_PATH = TOOLS_DIR / "registry.json"
AGENTS_MD_PATH = ROOT_DIR / "AGENTS.md"
LEARN_SKILL_PATH = SKILLS_DIR / "learn-router" / "SKILL.md"

EXCLUDED_DIRS = {
    ".git",
    ".gradle",
    ".idea",
    "build",
    "target",
    "run",
    "node_modules",
    "dist",
    "out",
    "classes",
    "__pycache__",
}

SHARED_LIBS: dict[str, Path] = {
    "mopofabriclib": WORKSPACE_DIR / "MopoFabricLib",
    "agentlib": WORKSPACE_DIR / "AgentLib",
    "mopolib": WORKSPACE_DIR / "MopoLib",
}

PREFERRED_JAVAP = Path(r"C:\Users\ajwer\.jdks\corretto-25.0.5.1\bin\javap.exe")
PREFERRED_IDEA = Path(r"C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.1.1\bin\idea64.exe")


def rel(path: Path) -> str:
    """Return a POSIX-style path relative to the repo root when possible."""
    try:
        return path.resolve().relative_to(ROOT_DIR.resolve()).as_posix()
    except ValueError:
        return path.resolve().as_posix()


def find_javap() -> Path | None:
    if PREFERRED_JAVAP.is_file():
        return PREFERRED_JAVAP
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidate = Path(java_home) / "bin" / "javap.exe"
        if candidate.is_file():
            return candidate
    found = shutil.which("javap")
    return Path(found) if found else None


def find_idea() -> Path | None:
    local_app_data = os.environ.get("LOCALAPPDATA")
    if local_app_data:
        toolbox_cmd = Path(local_app_data) / "JetBrains" / "Toolbox" / "scripts" / "idea.cmd"
        if toolbox_cmd.is_file():
            return toolbox_cmd
    if PREFERRED_IDEA.is_file():
        return PREFERRED_IDEA
    jetbrains_dir = Path(r"C:\Program Files\JetBrains")
    if jetbrains_dir.is_dir():
        matches = sorted(jetbrains_dir.glob(r"IntelliJ IDEA*\bin\idea64.exe"), reverse=True)
        if matches:
            return matches[0]
    found = shutil.which("idea64") or shutil.which("idea")
    return Path(found) if found else None


def resolve_workspace_project(name_or_path: str) -> Path:
    """Resolve a project name (case-insensitive) under workspace/ or an explicit path."""
    direct = Path(name_or_path)
    if direct.exists():
        return direct.resolve()
    rel_root = ROOT_DIR / name_or_path
    if rel_root.exists():
        return rel_root.resolve()
    if WORKSPACE_DIR.is_dir():
        target_lower = name_or_path.lower()
        for child in WORKSPACE_DIR.iterdir():
            if child.is_dir() and child.name.lower() == target_lower:
                return child.resolve()
    raise FileNotFoundError(f"Project not found: {name_or_path}")
