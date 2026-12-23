---
name: blender-workflow
description: >-
  Hybrid Blender & Minecraft map creation workflow combining Planner architecture,
  modular section-by-section Python (`bpy`) scripts (terrain first, then structures),
  live Blender MCP inspection and artistic refinement, block-grid-first Minecraft
  schematic conversion, and the reusable `workspace/BlenderAssets/` asset library.
  Activate whenever building, editing, or refining 3D scenes, assets, or Minecraft
  maps/spawns in Blender.
---

# Hybrid Blender & Minecraft Map Workflow

## Three Responsibilities

| Component | Responsibility |
| :--- | :--- |
| **Planner** | Design and architecture — theme, layout, dimensions, districts, elevation, building styles, and Minecraft block palettes |
| **Python** | Modular procedural construction — terrain, structures, and props built in separate scripts/collections |
| **Blender MCP** | Live inspection and artistic refinement — open the scene, verify proportions/sightlines, move objects, and tweak details |

## 5-Step Map & Scene Workflow

1. **Plan Before Scripting**
   - Establish the theme, total footprint/dimensions, coordinate origin, districts, elevation tiers, road/path network, water level, building styles, and Minecraft block palettes.
   - Design around Minecraft's `1 m = 1 block` integer grid from the start (`MC (+X East, +Y Up, +Z South)` ↔ `Blender (+X East, +Y North, +Z Up)`).

2. **Generate Terrain First (Python)**
   - Build terrain, islands/cliffs, water/rivers/harbors, elevation pads, and primary paths in a dedicated module and collection (e.g., `01_terrain.py` → `01_Terrain`).
   - Inspect and refine the terrain via Blender MCP (or viewport preview) to verify ground heights, clearances, and buildable pads before creating any buildings.

3. **Build Structures in Sections (Python)**
   - Keep every district or major structure in its own separate Python module and Blender collection (e.g., `02_spawn_plaza.py`, `03_castle.py`, `04_village.py`, `05_harbor.py`, `06_trees_and_decor.py`), anchored onto the verified terrain.
   - Check `workspace/BlenderAssets/README.md` first and reuse/improve existing buildings, trees, decorations, paths, and structures instead of starting from scratch.
   - Check `workspace/References/Blender/SpawnImages/` and build multi-plane facades (pillars, buttresses, corbels, shutters, wrapped flower boxes) with concave swept roofs rather than flat walls or basic 45° triangle roofs.

4. **Inspect & Iterate (Blender MCP + Python)**
   - Start with `python3.15 instructions/scripts/ag.py tool run mc_asset_loop inspect <slug>` (AST summary, PvP/gen-symmetry audit, and 20×20 ASCII map) before reading full `.py` modules.
   - Open the scene via `blender_mcp_execute` to inspect placement, proportions, sightlines, and transitions.
   - **Regenerate sections with Python** for structural or bulk layout changes—use `mc_asset_loop.live_rebuild("<slug>")` in live Blender MCP (compact inline summary, zero JSON spill) or `ag.py tool run mc_asset_loop run <slug> --render --sync-readme` headlessly, and inspect the single labeled 3×2 `output/renders/contact_sheet.png` instead of reading 6 separate PNGs. **Use Blender MCP** for targeted artistic tweaks, and `mc_asset_loop watch <slug>` for 0-token manual local iteration.

5. **Export to Minecraft**
   - Before exporting `.schem`, `.litematic`, or world files, verify all six conversion checks:
     1. Block-grid alignment (`1 unit = 1 block`, integer coordinates)
     2. Valid Minecraft block palettes and blockstates
     3. Clean voxelization of geometry
     4. Texture/material-to-block conversion
     5. Structural integrity (no unintended floating or unsupported gravity blocks)
     6. Correct schematic orientation, dimensions, and spawn coordinates
   - Run `python3.15 instructions/scripts/ag.py tool run mc_voxel_validate <voxels.json.gz>` as a dry-run first, and hold writing `.schem`/`.litematic` until the user views and approves the `.blend` in Blender when requested.

## Reusable Asset Library (`workspace/BlenderAssets/`)

- Store reusable parametric Python builders, `.blend`, and `.schem` assets under `buildings/`, `trees/`, `decorations/`, `paths/`, and `structures/`.
- Use `1 unit = 1 MC block`, base-center origin `(0, 0, 0)`, explicit MC block palettes, and clean collection naming.
- Catalog new or improved assets in `workspace/BlenderAssets/README.md`.

## Execution & Safety Notes

- **Check MCP readiness first**: Run `blender_mcp_execute(action="status")` (and `action="list_tools"` when connected). If `blender-mcp` or the live add-on is unavailable, inform the user (`https://www.blender.org/lab/mcp-server/`) rather than silently skipping MCP inspection.
- **Live-session safety**: Never call `bpy.ops.wm.read_factory_settings()` in a live Blender MCP session (it unloads the add-on).
- **Headless script runner**: Run modular Python scripts via `python3.15 instructions/scripts/ag.py tool run blender_local <script.py> ...` (`BypassSandbox: true`) or `blender_studio_render`, and preview `.glb` exports in `gemcad_viewer_open`.
- **Rules & 5.x gotchas**: See [blender.md](../../rules/blender.md) for local Steam Blender setup and Blender 5.3 `bpy` API changes.
