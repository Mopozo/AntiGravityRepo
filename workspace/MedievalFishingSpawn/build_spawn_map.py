"""Main builder, pine forest & medieval props pass, validators, and schematic exporter
for the Floating Medieval Sky-Island Fishing RNG Spawn Map ("Aethelgard Spire").

Run via:
  python3.15 workspace/MedievalFishingSpawn/build_spawn_map.py
"""
from __future__ import annotations

import gzip
import json
import math
import os
import random
import sys
import time
from typing import Dict, List, Set, Tuple

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from schematic_io import (
    validate_all_blockstates,
    verify_litematic,
    verify_schem,
    write_litematic,
    write_sponge_schem,
)
from structures_castle_village import (
    build_crates_sanctuary,
    build_hilltop_citadel,
    build_spawn_and_leaderboards,
)
from structures_special import (
    build_blacksmith_and_waterwheel,
    build_dungeon_cavern,
    build_enchanter_tower_and_relic,
    build_harbor_fishing_and_lighthouse,
)
from terrain_island import SPAWN_POS, WATER_Y, build_terrain_and_water
from voxel_engine import (
    VoxelWorld,
    build_gnarled_oak,
    build_lantern_post,
    build_medieval_pine,
    build_weeping_willow,
)

Z_DECOR = "11_Forest_And_Decor"


# ---------------------------------------------------------------------------
# 11: Custom Medieval Pine Forest, Oaks, Willows, Boulders & Flora
# ---------------------------------------------------------------------------

def _is_clear_for_tree(x: int, z: int) -> bool:
    """Keep sightlines, structures, roads, water, and dungeon clear of tree trunks."""
    # Spawn Plaza & Leaderboards + clear N sightline toward Castle Keep!
    if -16 <= x <= 16 and -18 <= z <= 27:
        return False
    if -7 <= x <= 13 and -38 <= z <= -12:
        return False  # Central vista corridor up to Castle
    # Castle Keep footprint
    if -12 <= x <= 27 and -64 <= z <= -32:
        return False
    # Crates Rotunda + E road + clear West camera sightline
    if math.hypot(x - 38, z - 6) < 15.5:
        return False
    if 10 <= x <= 28 and -2 <= z <= 14:
        return False
    # Blacksmith yard + millstream + waterwheel
    if -49 <= x <= -19 and -17 <= z <= 12:
        return False
    # Enchanter cottage & turret
    if -49 <= x <= -24 and 14 <= z <= 35:
        return False
    # Harbor Quay, Lagoon, Pier, Lighthouse
    if -25 <= x <= 46 and 28 <= z <= 64:
        return False
    # Dungeon Gatehouse & road & cavern roof skylights
    if math.hypot(x - 28, z + 20) < 9.5:
        return False
    if 40 <= x <= 53 and -36 <= z <= -27:
        return False
    # Upper Pond & Waterfall Grotto mouth
    if math.hypot(x + 18, z + 40) < 10.5:
        return False
    if -26 <= x <= -15 and -34 <= z <= -20:
        return False
    # West void waterfall brook
    if -65 <= x <= -40 and 8 <= z <= 14:
        return False
    return True


def build_forest_and_decor(world: VoxelWorld, heightmap: Dict[Tuple[int, int], int]) -> None:
    rng = random.Random(1453)

    # Curated + organic medieval conifer pines framing ridges & cliff edges (e9b0c33e!)
    curated_pines = [
        # West & North-West cliff slopes behind Upper Pond & Blacksmith
        (-32, -46, 16), (-38, -36, 15), (-44, -24, 14), (-52, -14, 13), (-54, -2, 12),
        (-28, -54, 15), (-22, -56, 13), (-46, -42, 12),
        # East & North-East Dungeon Mountain forest ridge
        (34, -46, 17), (44, -50, 16), (54, -44, 14), (58, -32, 13), (56, -20, 15),
        (52, -8, 16), (56, 4, 13), (56, 18, 14), (48, -14, 12), (38, -48, 14),
        # South-East behind Crates & Lighthouse cliff
        (52, 26, 14), (48, 36, 13), (49, 46, 11), (32, 24, 12), (26, 22, 13),
        # South-West Enchanter ridge
        (-52, 18, 14), (-54, 28, 13), (-46, 40, 12), (-36, 40, 13), (-28, 38, 11),
        # Midground village pockets framing sightlines without blocking roads
        (-16, -4, 10), (19, -24, 14), (24, -36, 15), (16, -34, 12), (-22, 34, 11),
        (24, 16, 12), (26, -6, 11), (-46, 12, 13), (44, 24, 12), (62, -24, 11),
    ]
    placed: List[Tuple[int, int]] = []
    for i, (px, pz, h) in enumerate(curated_pines):
        ty = heightmap.get((px, pz))
        if ty is None or ty < 45:
            continue
        if not _is_clear_for_tree(px, pz):
            continue
        build_medieval_pine(world, px, ty + 1, pz, height=h, seed=100 + i * 13, zone=Z_DECOR)
        placed.append((px, pz))

    # Gnarled Medieval Oaks framing village terraces
    oaks = [
        (19, 14, 1.05), (-20, -14, 0.9), (32, -8, 1.0), (-50, 2, 0.95),
        (-36, 42, 0.95), (50, 14, 1.0), (22, 24, 0.85), (30, -40, 1.0),
    ]
    for i, (ox, oz, sc) in enumerate(oaks):
        ty = heightmap.get((ox, oz))
        if ty is None or ty < 45 or not _is_clear_for_tree(ox, oz):
            continue
        if any(math.hypot(ox - qx, oz - qz) < 5.0 for qx, qz in placed):
            continue
        build_gnarled_oak(world, ox, ty + 1, oz, scale=sc, seed=500 + i * 17, zone=Z_DECOR)
        placed.append((ox, oz))

    # Weeping Willows beside the Upper Pond & Lagoon banks
    willows = [(-27, -38), (-10, -49), (-26, 36), (29, 34)]
    for i, (wx, wz) in enumerate(willows):
        ty = heightmap.get((wx, wz))
        if ty is None or ty < 44:
            continue
        build_weeping_willow(world, wx, ty + 1, wz, seed=900 + i * 29, zone=Z_DECOR)

    # Wildflowers, ferns, tall grass, moss carpets & tiny mossy boulders
    flowers = ["poppy", "dandelion", "blue_orchid", "cornflower", "allium", "short_grass", "short_grass", "fern"]
    for (x, z), ty in heightmap.items():
        if ty < 46:
            continue
        surf = world.get(x, ty, z)
        if surf not in ("minecraft:grass_block", "minecraft:moss_block", "minecraft:podzol"):
            continue
        if world.get(x, ty + 1, z) is not None:
            continue
        if not _is_clear_for_tree(x, z):
            continue
        rv = rng.random()
        if rv < 0.085:
            world.set(x, ty + 1, z, rng.choice(flowers), Z_DECOR)
        elif rv < 0.095:
            world.set(x, ty + 1, z, "moss_carpet", Z_DECOR)
        elif rv < 0.098:
            # Small mossy cliff boulder
            world.set(x, ty + 1, z, "mossy_cobblestone" if rng.random() < 0.5 else "cobblestone", Z_DECOR)
            if rng.random() < 0.45:
                world.set(x + 1, ty + 1, z, "andesite", Z_DECOR, overwrite=False)

    # Hay bales & barrels tucked along Spawn/Village corners
    for hx, hy, hz in ((-13, 53, -9), (-14, 53, -9), (14, 53, -8), (-33, 52, 4), (-29, 55, 29)):
        world.set(hx, hy, hz, "hay_block[axis=y]" if (hx + hz) % 2 == 0 else "barrel[facing=up]", Z_DECOR, overwrite=False)


# ---------------------------------------------------------------------------
# Headroom & Integrity Verification
# ---------------------------------------------------------------------------

def enforce_critical_clearance(world: VoxelWorld) -> None:
    """Guarantee walkable unobstructed air above key spawn, crate, forge, and portal anchors."""
    # World Spawn Plaza center
    world.clear_box(-3, 53, -3, 3, 60, 3)
    # Leaderboards podium approach
    world.clear_box(-4, 54, 13, 4, 59, 16)
    # Dungeon staging platform
    world.clear_box(45, 46, -35, 50, 52, -28)
    # Enchanter interior entrance path
    world.clear_box(-28, 55, 23, -26, 58, 25)


def run_assertions(world: VoxelWorld, crate_coords: List[Dict]) -> None:
    # 1. Check bounds
    bx0, bx1 = world.bounds_x
    by0, by1 = world.bounds_y
    bz0, bz1 = world.bounds_z
    for (x, y, z) in world.cells:
        assert bx0 <= x <= bx1 and by0 <= y <= by1 and bz0 <= z <= bz1, f"Out of bounds: {(x, y, z)}"

    # 2. Solid floor + clear headroom at World Spawn
    sx, sy, sz = SPAWN_POS
    assert world.get(sx, sy, sz) is not None, "Missing floor at World Spawn!"
    for hy in range(1, 7):
        assert world.get(sx, sy + hy, sz) is None, f"Blocked headroom above Spawn at Y={sy + hy}: {world.get(sx, sy + hy, sz)}"

    # 3. All 6 MopoCrates pedestals + hologram air clear
    assert len(crate_coords) == 6, f"Expected 6 crates, got {len(crate_coords)}"
    for c in crate_coords:
        cx, cy, cz = c["x"], c["y"], c["z"]
        assert world.get(cx, cy - 1, cz) is not None, f"Crate {c['name']} missing pedestal base!"
        assert world.get(cx, cy, cz) is not None, f"Crate {c['name']} missing anchor block!"
        for hy in range(1, 6):
            assert world.get(cx, cy + hy, cz) is None, f"Crate {c['name']} hologram blocked at Y={cy + hy}!"

    # 4. Critical landmarks solid & accessible
    checks = [
        ("Enchanter Table", -34, 55, 24),
        ("Main Fishing Pier", 0, 46, 50),
        ("Grotto Fishing Deck", -18, 47, -23),
        ("Upper Pond Fishing Dock", -13, 58, -35),
        ("Dungeon Staging Platform", 48, 45, -32),
        ("Leaderboards #1 Podium", 0, 55, 18),
    ]
    for label, x, y, z in checks:
        assert world.get(x, y, z) is not None, f"Missing block at {label} ({x}, {y}, {z})"


# ---------------------------------------------------------------------------
# Main
# ---------------------------------------------------------------------------

def main() -> int:
    t0 = time.perf_counter()
    out_dir = os.path.join(SCRIPT_DIR, "output")
    os.makedirs(out_dir, exist_ok=True)

    world = VoxelWorld()
    heightmap = build_terrain_and_water(world)
    build_spawn_and_leaderboards(world)
    crate_coords, crates_center = build_crates_sanctuary(world)
    build_hilltop_citadel(world)
    build_blacksmith_and_waterwheel(world)
    build_enchanter_tower_and_relic(world)
    build_harbor_fishing_and_lighthouse(world)
    build_dungeon_cavern(world)
    build_forest_and_decor(world, heightmap)
    enforce_critical_clearance(world)

    flat = world.to_flat_dict()
    by_zone = world.by_zone()
    unique_states = validate_all_blockstates(flat)
    run_assertions(world, crate_coords)

    dt_gen = time.perf_counter() - t0
    print(f"[GEN] Built {len(flat):,} blocks | {len(unique_states)} states | {len(by_zone)} zones in {dt_gen:.2f}s")

    # Export Sponge .schem v2
    schem_path = os.path.join(out_dir, "medieval_fishing_spawn.schem")
    schem_info = write_sponge_schem(flat, schem_path, spawn_offset=SPAWN_POS, data_version=3955)
    schem_check = verify_schem(schem_path)
    assert schem_check["non_air_count"] == len(flat), "Sponge .schem non-air count mismatch!"
    print(f"[SCHEM] OK {schem_check['width']}x{schem_check['height']}x{schem_check['length']} | palette={schem_check['palette_size']} | blocks={schem_check['non_air_count']:,} | {schem_info['bytes']:,} B")

    # Export Litematica v6
    lite_path = os.path.join(out_dir, "medieval_fishing_spawn.litematic")
    lite_info = write_litematic(
        flat,
        lite_path,
        name="Aethelgard Medieval Fishing Spawn",
        region_name="MedievalFishingSpawn",
        data_version=3955,
    )
    lite_check = verify_litematic(lite_path)
    assert lite_check["non_air_count"] == len(flat), "Litematica non-air count mismatch!"
    print(f"[LITEMATIC] OK {lite_check['width']}x{lite_check['height']}x{lite_check['length']} | palette={lite_check['palette_size']} | bits={lite_check['bits_per_block']} | blocks={lite_check['non_air_count']:,} | {lite_info['bytes']:,} B")

    # Save zone-grouped gzipped JSON for Blender builder
    palette_strs = sorted(unique_states)
    pal_idx = {b: i for i, b in enumerate(palette_strs)}
    zone_payload: Dict[str, List[List[int]]] = {}
    for zname, zdict in by_zone.items():
        zone_payload[zname] = [[x, y, z, pal_idx[b]] for (x, y, z), b in zdict.items()]
    voxels_json_gz = os.path.join(out_dir, "spawn_voxels.json.gz")
    with gzip.open(voxels_json_gz, "wt", encoding="utf-8", compresslevel=5) as f:
        json.dump(
            {
                "spawn_pos": list(SPAWN_POS),
                "water_y": WATER_Y,
                "palette": palette_strs,
                "zones": zone_payload,
            },
            f,
        )
    print(f"[JSON.GZ] Saved {voxels_json_gz} ({os.path.getsize(voxels_json_gz):,} B)")

    # Write server setup coordinates guide
    coord_md = os.path.join(out_dir, "map_coordinates.md")
    lines = [
        "# Aethelgard Spire — Floating Medieval Fishing RNG Spawn Coordinates Guide",
        "",
        "Paste `medieval_fishing_spawn.schem` using WorldEdit or FAWE (`//schem load medieval_fishing_spawn` -> `//paste`), or load `medieval_fishing_spawn.litematic` in Litematica.",
        f"Both `Offset` and `WEOffset` are aligned directly to **`/setworldspawn {SPAWN_POS[0]} {SPAWN_POS[1] + 1} {SPAWN_POS[2]}`** (standing on block `{SPAWN_POS}`), facing North (`-Z`) toward the Lantern Fountain Monument and towering Hilltop Citadel Keep.",
        "",
        f"- **Dimensions**: `{schem_check['width']} × {schem_check['height']} × {schem_check['length']}` blocks",
        f"- **Total Non-Air Blocks**: `{len(flat):,}` (`{schem_check['palette_size']}` unique blockstates)",
        f"- **Harbor Water Level**: `Y = {WATER_Y}`",
        "- **Minecraft DataVersion**: `3955` (MC 1.21.1+, seamlessly upgraded by 1.21.4–26.3 DataFixerUpper)",
        "",
        "## Core Landmarks & NPC / Plugin Setup",
        "",
        "| Area / Landmark | Minecraft Coordinates `(X, Y, Z)` | Notes |",
        "| :--- | :--- | :--- |",
        f"| **World Spawn** | `({SPAWN_POS[0]}, {SPAWN_POS[1] + 1}, {SPAWN_POS[2]})` | Compass-rose plaza (floor block `Y = {SPAWN_POS[1]}`) |",
        "| **Lantern Fountain Monument** | `(0, 52, -8)` | Central glowing medieval landmark |",
        "| **Leaderboards Hall — #1 Gold** | `(0, 56, 18)` | Podium top facing North (`-Z`) |",
        "| **Leaderboards Hall — #2 Iron** | `(-4, 55, 17)` | Podium top facing North (`-Z`) |",
        "| **Leaderboards Hall — #3 Copper** | `(4, 55, 17)` | Podium top facing North (`-Z`) |",
        "| **Leaderboard Wall — Richest** | `(-7, 57, 22)` | Hologram/sign wall |",
        "| **Leaderboard Wall — Top Catches** | `(0, 58, 23)` | Center main hologram/sign wall |",
        "| **Leaderboard Wall — Dungeons** | `(7, 57, 22)` | Hologram/sign wall |",
        "| **Info & Rules Lectern** | `(-5, 53, 3)` | Just off spawn center |",
        "| **Blacksmith Anvil Courtyard** | `(-29, 52, -5)` | Facing East bridge; 2 anvils, smithing table, grindstone, cauldron |",
        "| **Blacksmith Lava Forge Hearth** | `(-42, 52, -5)` | Recessed lava hearth + smoking chimney |",
        "| **Blacksmith Waterwheel** | `(-22, 50, 6)` | Turning timber wheel in millstream |",
        "| **Enchanter Cottage — Table** | `(-34, 55, 24)` | Full 15+ bookshelf ring, lectern, brewing stand |",
        "| **Enchanter Wizard Turret & Relic** | `(-43, 86, 29)` | Floating amethyst crystal relic crowning turret |",
        "| **Crates Vault Rotunda Center** | `(" + f"{crates_center[0]}, {crates_center[1] + 1}, {crates_center[2]}" + ")` | Open colonnade rotunda East of Spawn |",
        "| **Hilltop Citadel Keep Entrance** | `(8, 70, -41)` | Grand arched keep hall atop north cliff |",
        "| **Citadel Central Spire Peak** | `(8, 112, -48)` | Tallest point of the floating island |",
        "| **Coastal Striped Lighthouse** | `(37, 47, 43)` | Beacon gallery rises to `Y = 74`, cap `Y = 80` |",
        "| **Moored Medieval Fishing Cog** | `(18, 45, 45)` | Floating in East Harbor Lagoon |",
        "| **Fishmonger / Sell Stalls** | `(-15, 47, 30)`, `(-9, 47, 30)`, `(-3, 47, 30)` | 3 waterfront sell NPC stalls |",
        "| **Dungeon Bastion Gatehouse** | `(28, 53, -20)` | Ruined twin-tower entrance to cavern stair |",
        "| **Dungeon Party Staging Platform** | `(48, 46, -32)` | Flat platform for `MopoDungeons` NPCs/queues |",
        "| **Dungeon Rune Portal Arch** | `(53, 46, -32)` | Monumental glowing portal facing West (`-X`) |",
        "",
        "## `MopoRngFishing` Fishing Spots (4 Distinct Areas)",
        "",
        "| Fishing Spot | Player Standing `(X, Y, Z)` | Water Surface `Y` | Vibe |",
        "| :--- | :--- | :--- | :--- |",
        "| **Main T-Head Harbor Pier** | `(0, 47, 50)` | `44` | Spacious open lagoon casting deck w/ crane |",
        "| **Lighthouse Angler Jetty** | `(27, 47, 43)` | `44` | Coastal jetty by moored cog & lighthouse |",
        "| **Secret Waterfall Grotto** | `(-18, 48, -23)` | `46` | Hidden cave behind curtain waterfall + amethyst |",
        "| **Upper Alpine Spring Pond** | `(-13, 59, -35)` | `58` | Scenic mountain spring beneath castle waterfall |",
        "",
        "## `MopoCrates` Pedestal Locations (6 Rarity Crates)",
        "",
        "| Rarity | Crate Anchor `(X, Y, Z)` | Hologram Height (`Y + 2.55`) | Accent Block |",
        "| :--- | :--- | :--- | :--- |",
    ]
    for c in crate_coords:
        lines.append(f"| **{c['name']}** | `({c['x']}, {c['y']}, {c['z']})` | `{c['y'] + 2.55:.2f}` | `{c['gem']}` |")

    with open(coord_md, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"[DOCS] Saved {coord_md}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
