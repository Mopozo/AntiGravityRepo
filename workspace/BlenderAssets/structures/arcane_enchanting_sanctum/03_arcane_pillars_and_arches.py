"""03_arcane_pillars_and_arches.py — Asymmetrical Celestial Atelier tower, gabled rose-window wing,
waterfall grotto, and grand vaulted arches spanning OVER the enchanting pavilion.

Reference grounding:
- f016f4 (Celestial Atelier): Asymmetric tall round tower + lower gabled wing with circular rose window & dark-oak timber framing on white quartz/calcite plaster.
- ff466a (Wizard Tower): Steep conical purple/amethyst wizard roof with dark-oak battlement crown & timber balcony.
- c7528d (Star Observatory) + 953de2 (Sidiomc): Grand overhead vaulted arches with amethyst underside & translucent purple stained-glass skylight ribs spanning right OVER the enchanting table.
- 49a688 (Waterfall Library): Tall East/NE stone-and-timber waterfall grotto cascading into the glowing pool.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld

ZONE = "03_Arcane_Pillars_And_Arches"


def _connect6(world: VoxelWorld, pts: list[tuple[int, int, int]], block_fn) -> None:
    """Place a strictly 6-connected voxel curve between consecutive 3D control points."""
    for i in range(len(pts) - 1):
        x, y, z = pts[i]
        tx, ty, tz = pts[i + 1]
        idx = 0
        while (x, y, z) != (tx, ty, tz):
            world.set(x, y, z, block_fn(x, y, z, i, idx), ZONE)
            dx = 0 if x == tx else (1 if tx > x else -1)
            dy = 0 if y == ty else (1 if ty > y else -1)
            dz = 0 if z == tz else (1 if tz > z else -1)
            if dy != 0 and (abs(ty - y) >= max(abs(tx - x), abs(tz - z))):
                y += dy
            elif abs(tx - x) >= abs(tz - z) and dx != 0:
                x += dx
            elif dz != 0:
                z += dz
            elif dy != 0:
                y += dy
            idx += 1
        world.set(tx, ty, tz, block_fn(tx, ty, tz, i, idx), ZONE)


def _build_nw_wizard_tower(world: VoxelWorld) -> None:
    """Asymmetrical tall NW Wizard / Celestial Tower at (-8, -7) with conical amethyst roof."""
    cx, cz = -8, -7
    radius = 3.3

    # Cylindrical white quartz plaster shaft (y=2..13) with dark-oak timber ribs & glowing windows
    for y in range(2, 14):
        for dx in range(-4, 5):
            for dz in range(-4, 5):
                d = math.hypot(dx, dz)
                if 2.35 <= d <= radius:
                    x, z = cx + dx, cz + dz
                    # Leave clean doorway facing SE into the main hall at y=2..4
                    if y in (2, 3, 4) and dx >= 1 and dz >= 1:
                        continue
                    is_post = (abs(dx) == 3 and dz == 0) or (dx == 0 and abs(dz) == 3) or (abs(dx) == 2 and abs(dz) == 2)
                    is_window = y in (5, 6, 9, 10) and ((dx == 0 and dz == 3) or (dx == 3 and dz == 0) or (dx == -3 and dz == 0) or (dx == 0 and dz == -3))
                    if is_window:
                        blk = "ochre_froglight" if y in (5, 9) else "white_stained_glass"
                    elif y in (2, 7, 11, 13):
                        blk = "dark_oak_log"
                    elif is_post:
                        blk = "dark_oak_log"
                    else:
                        blk = "smooth_quartz" if (x + y + z) % 4 != 0 else "calcite"
                    world.set(x, y, z, blk, ZONE)

    # Interior floor decks at y=7 and y=11
    for fy in (7, 11):
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if math.hypot(dx, dz) <= 2.4:
                    world.set(cx + dx, fy, cz + dz, "dark_oak_planks", ZONE)

    # Wrapping wooden observation balcony at y=11 (from Celestial Atelier f016f4 & Wizard Tower ff466a)
    for dx in range(-5, 6):
        for dz in range(-5, 6):
            d = math.hypot(dx, dz)
            if 3.2 < d <= 4.5:
                x, z = cx + dx, cz + dz
                world.set(x, 11, z, "dark_oak_slab[type=top]", ZONE)
                if d >= 3.85:
                    world.set(x, 12, z, "dark_oak_fence", ZONE)
                    if (abs(dx) == 4 and dz == 0) or (dx == 0 and abs(dz) == 4):
                        world.set(x, 13, z, "lantern[hanging=false]", ZONE)

    # Steep conical purple/amethyst wizard roof (y=14..21) — directly from ff466a!
    for y in range(14, 22):
        t = (y - 14) / 7.0
        r_outer = 4.6 * (1.0 - 0.54 * t)
        r_inner = max(0.0, r_outer - 1.15)
        for dx in range(-5, 6):
            for dz in range(-5, 6):
                d = math.hypot(dx, dz)
                if r_inner <= d <= r_outer:
                    x, z = cx + dx, cz + dz
                    if y == 14 and d > r_outer - 0.75:
                        blk = "dark_oak_planks"
                    elif (x + y + z) % 5 == 0 and y > 15:
                        blk = "magenta_stained_glass"
                    elif (x + y) % 3 == 0:
                        blk = "purpur_block"
                    else:
                        blk = "amethyst_block"
                    world.set(x, y, z, blk, ZONE)

    # Dark-oak battlement crown at y=21..22 (exact silhouette from ff466a!)
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if max(abs(dx), abs(dz)) == 2:
                world.set(cx + dx, 21, cz + dz, "dark_oak_planks", ZONE)
                if (dx + dz) % 2 == 0:
                    world.set(cx + dx, 22, cz + dz, "dark_oak_slab[type=bottom]", ZONE)
            elif max(abs(dx), abs(dz)) <= 1:
                world.set(cx + dx, 21, cz + dz, "amethyst_block", ZONE)


def _build_west_rose_window_wing(world: VoxelWorld) -> None:
    """Lower gabled West wing at x=-10 (z=-2..4) with circular stained-glass rose window (from Celestial Atelier f016f4)."""
    wx = -10
    # Base plaster & timber wall (y=2..10, z=-2..4)
    for z in range(-2, 5):
        for y in range(2, 11):
            # Gable taper above y=7
            half_w = 3 - max(0, y - 7)
            if abs(z - 1) > half_w:
                continue
            # Circular rose window centered at (y=6, z=1), radius 2.2
            dist_win = math.hypot(y - 6.0, z - 1.0)
            if dist_win <= 1.9:
                if y == 6 and z == 1:
                    blk = "ochre_froglight"
                elif y == 6 or z == 1:
                    blk = "dark_oak_fence"
                elif (y + z) % 2 == 0:
                    blk = "purple_stained_glass"
                else:
                    blk = "magenta_stained_glass"
            elif 1.9 < dist_win <= 2.65:
                blk = "dark_oak_log"
            elif abs(z - 1) == half_w or y == 2:
                blk = "dark_oak_log"
            else:
                blk = "smooth_quartz"
            world.set(wx, y, z, blk, ZONE)

    # Gable roof overhang eaves (dark-oak trim + amethyst ridge)
    for step in range(4):
        ry = 7 + step
        for sign in (-1, 1):
            rz = 1 + sign * (3 - step)
            for rx in (wx - 1, wx, wx + 1):
                world.set(rx, ry + 1, rz, "dark_oak_slab[type=bottom]" if rx != wx else "dark_oak_planks", ZONE)
    for rx in (wx - 1, wx, wx + 1):
        world.set(rx, 11, 1, "amethyst_block", ZONE)
    world.set(wx - 1, 12, 1, "end_rod[facing=up]", ZONE)


def _build_east_waterfall_grotto(world: VoxelWorld) -> None:
    """Tall East/NE Waterfall Grotto at x=9..10, z=-5..-2 cascading into the glowing sunken pool (from 49a688)."""
    # Framed quartz & dark-oak cliff arch behind the waterfall
    for z in (-5, -4, -3, -2):
        for y in range(2, 13):
            if z in (-5, -2):
                blk = "dark_oak_log" if y in (2, 6, 10, 12) else "smooth_quartz"
                world.set(10, y, z, blk, ZONE)
                if y <= 8:
                    world.set(9, y, z, "calcite" if y % 2 == 0 else "smooth_quartz", ZONE)
            else:
                # Back wall behind water
                world.set(10, y, z, "smooth_quartz" if y % 3 != 0 else "amethyst_block", ZONE)
                if y == 12:
                    world.set(9, y, z, "dark_oak_log", ZONE)
                elif y == 11:
                    # Source waterfall ledge
                    world.set(9, y, z, "water", ZONE)
                else:
                    # Real cascading waterfall down to the glowing pool!
                    world.set(9, y, z, "water", ZONE)

    # Grotto crown cornice
    for z in range(-5, -1):
        world.set(10, 13, z, "dark_oak_slab[type=bottom]", ZONE)
        world.set(9, 13, z, "dark_oak_slab[type=bottom]", ZONE)


def _build_overhead_vaulted_arches(world: VoxelWorld) -> None:
    """Grand intersecting overhead arches spanning RIGHT OVER the enchanting table (-1, 16, 1)
    with translucent purple stained-glass observatory ribs (from Star Observatory c7528d & Sidiomc 953de2)."""
    # 4 main pavilion perimeter piers (wide open spacing so players walk freely everywhere!)
    piers = [
        (-8, 7, 10),   # SW pier
        (5, 8, 10),    # SE pier (beside south entrance & bridge)
        (6, -5, 11),   # NE pier (anchors waterfall grotto)
        (-7, -3, 10),  # NW pier (connects into the wizard tower)
    ]
    for px, pz, top_y in piers:
        for y in range(2, top_y + 1):
            if y == 2:
                world.set(px, y, pz, "smooth_quartz", ZONE)
                for ox, oz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if world.get(px + ox, 1, pz + oz) not in (None, "water"):
                        world.set(px + ox, 2, pz + oz, "quartz_slab[type=bottom]", ZONE)
            elif y in (6, top_y):
                world.set(px, y, pz, "dark_oak_log", ZONE)
            else:
                world.set(px, y, pz, "smooth_quartz", ZONE)
        # Capital finial
        world.set(px, top_y + 1, pz, "amethyst_block", ZONE)
        world.set(px, top_y + 2, pz, "lantern[hanging=false]", ZONE)

    # Arch 1 (SW -> Apex -> NE): sweeps directly OVER (-1, 16, 1)
    arch_sw_ne = [
        (-8, 10, 7),
        (-6, 12, 5),
        (-4, 14, 3),
        (-2, 15, 2),
        (-1, 16, 1),  # High apex DIRECTLY OVER enchanting table!
        (1, 15, -1),
        (3, 14, -2),
        (5, 12, -4),
        (6, 11, -5),
    ]
    # Arch 2 (SE -> Apex -> NW Tower): cross-vault rib spanning OVER (-1, 16, 1)
    arch_se_nw = [
        (5, 10, 8),
        (3, 12, 6),
        (1, 14, 4),
        (0, 15, 2),
        (-1, 16, 1),  # Shared grand apex keystone!
        (-3, 15, 0),
        (-5, 14, -1),
        (-6, 12, -2),
        (-7, 10, -3),
    ]

    def _arch_blk(x: int, y: int, z: int, seg: int, idx: int) -> str:
        if x == -1 and z == 1 and y == 16:
            return "amethyst_block"
        if (x + y + z) % 3 == 0:
            return "amethyst_block"
        return "dark_oak_log"

    _connect6(world, arch_sw_ne, _arch_blk)
    _connect6(world, arch_se_nw, _arch_blk)

    # Sculptural quartz upper spine & glowing purple stained-glass skylight petals around the apex
    # (gives Star Observatory dome lightness without blocking the sky!)
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            r = math.hypot(dx, dz)
            if 1.2 <= r <= 4.3:
                x, z = -1 + dx, 1 + dz
                # Gentle dome curve dropping from y=16 at center to y=13 at r=4
                y = round(16.2 - 0.19 * r * r)
                # Leave crisp open skylight wedges between ribs; fill dome halo near crown
                if r <= 2.6 or (abs(dx) == abs(dz)):
                    if world.get(x, y, z) is None:
                        blk = "purple_stained_glass" if (dx + dz) % 2 == 0 else "white_stained_glass"
                        world.set(x, y, z, blk, ZONE)

    # Crown finial atop the vaulted arch apex
    world.set(-1, 17, 1, "smooth_quartz", ZONE)
    world.set(-1, 18, 1, "amethyst_block", ZONE)
    world.set(-1, 19, 1, "end_rod[facing=up]", ZONE)


def build(world: VoxelWorld) -> None:
    _build_nw_wizard_tower(world)
    _build_west_rose_window_wing(world)
    _build_east_waterfall_grotto(world)
    _build_overhead_vaulted_arches(world)
