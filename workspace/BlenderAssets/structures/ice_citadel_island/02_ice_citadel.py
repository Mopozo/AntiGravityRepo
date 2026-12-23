"""02_Ice_Citadel — Back-left Gothic Ice Castle with stepped snow plinth, front staircase,
crenelated courtyard walls, steep snow-capped Gothic gable hall, tall central spire,
and flanking slender turrets matching the reference image.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld

ZONE = "02_Ice_Citadel"


def _spire_tower(
    world: VoxelWorld,
    cx: int,
    base_y: int,
    cz: int,
    half_w: int,
    shaft_h: int,
    spire_h: int,
    has_gallery: bool = True,
) -> None:
    """Builds a Gothic ice tower with buttressed plinth, arched lancet windows, snow cornice, and tall spire."""
    # Grounded foundation down to terrain
    for y in range(base_y - 3, base_y + 1):
        for dx in range(-half_w, half_w + 1):
            for dz in range(-half_w, half_w + 1):
                blk = "blue_ice" if (abs(dx) == half_w or abs(dz) == half_w) else "packed_ice"
                world.set(cx + dx, y, cz + dz, blk, ZONE)

    # Flared base buttress corners
    for dx in (-half_w - 1, half_w + 1):
        for dz in (-half_w, half_w):
            world.set(cx + dx, base_y, cz + dz, "blue_ice", ZONE)
            world.set(cx + dx, base_y + 1, cz + dz, "packed_ice", ZONE)
            world.stair(cx + dx, base_y + 2, cz + dz, "quartz", "east" if dx < 0 else "west", "bottom", ZONE)
    for dz in (-half_w - 1, half_w + 1):
        for dx in (-half_w, half_w):
            world.set(cx + dx, base_y, cz + dz, "blue_ice", ZONE)
            world.set(cx + dx, base_y + 1, cz + dz, "packed_ice", ZONE)
            world.stair(cx + dx, base_y + 2, cz + dz, "quartz", "south" if dz < 0 else "north", "bottom", ZONE)

    # Main vertical tower shaft with recessed arched windows
    top_shaft = base_y + shaft_h
    for y in range(base_y + 1, top_shaft + 1):
        rel_y = y - base_y
        for dx in range(-half_w, half_w + 1):
            for dz in range(-half_w, half_w + 1):
                on_x = abs(dx) == half_w
                on_z = abs(dz) == half_w
                if not (on_x or on_z):
                    # Hollow upper floors, solid floor plates
                    if rel_y in (1, shaft_h):
                        world.set(cx + dx, y, cz + dz, "packed_ice", ZONE)
                    else:
                        world.set(cx + dx, y, cz + dz, "air", ZONE)
                    continue

                is_corner = on_x and on_z
                if is_corner:
                    blk = "blue_ice" if (rel_y % 3 != 0) else "packed_ice"
                    world.set(cx + dx, y, cz + dz, blk, ZONE)
                else:
                    # Centered tall Gothic lancet window on each face
                    is_center = (dx == 0 and on_z) or (dz == 0 and on_x)
                    if is_center and 3 <= rel_y <= shaft_h - 2:
                        world.set(cx + dx, y, cz + dz, "blue_stained_glass" if rel_y % 2 == 0 else "light_blue_stained_glass", ZONE)
                    elif rel_y == shaft_h - 1 and is_center:
                        world.set(cx + dx, y, cz + dz, "snow_block", ZONE)
                    else:
                        blk = "packed_ice" if (dx + dz + y) % 3 != 0 else "blue_ice"
                        world.set(cx + dx, y, cz + dz, blk, ZONE)

    # Crisp snow-trimmed overhanging cornice / gallery
    cornice_y = top_shaft + 1
    if has_gallery:
        for dx in range(-half_w - 1, half_w + 2):
            for dz in range(-half_w - 1, half_w + 2):
                if abs(dx) == half_w + 1 and abs(dz) == half_w + 1:
                    continue
                if abs(dx) == half_w + 1 or abs(dz) == half_w + 1:
                    world.set(cx + dx, cornice_y, cz + dz, "snow_block", ZONE)
                    if (dx + dz) % 2 == 0:
                        world.slab(cx + dx, cornice_y + 1, cz + dz, "quartz", "bottom", ZONE)
                else:
                    world.set(cx + dx, cornice_y, cz + dz, "packed_ice", ZONE)

    # Slender stepped Gothic spire tapering cleanly to a 1-block needle tip
    spire_base = cornice_y + 1
    for dy in range(spire_h):
        t = dy / max(1, spire_h - 1)
        # Concave Gothic spire profile
        r = max(0.0, (half_w + 0.15) * ((1.0 - t) ** 1.28))
        ir = int(round(r))
        y = spire_base + dy
        if ir == 0:
            blk = "light_blue_stained_glass" if dy >= spire_h - 2 else ("packed_ice" if dy % 2 == 0 else "blue_ice")
            world.set(cx, y, cz, blk, ZONE)
        else:
            for dx in range(-ir, ir + 1):
                for dz in range(-ir, ir + 1):
                    if abs(dx) + abs(dz) > ir + (1 if ir >= 2 else 0):
                        continue
                    if (dx == 0 or dz == 0) and dy in (1, 3) and ir >= 2:
                        blk = "snow_block"
                    elif (dx + dz + dy) % 3 == 0:
                        blk = "blue_ice"
                    elif (dx + dz + dy) % 5 == 0:
                        blk = "light_blue_stained_glass"
                    else:
                        blk = "packed_ice"
                    world.set(cx + dx, y, cz + dz, blk, ZONE)


def build(world: VoxelWorld) -> None:
    # Castle centered on the raised back-left plateau: cx=-15, cz=-13, base_y=4
    cx, base_y, cz = -15, 4, -13

    # 1) Stepped Snow & Quartz Foundation Plinth (grounding into y=1..3 terrain)
    for y in range(1, base_y + 1):
        pad = 9 + (base_y - y)
        for dx in range(-pad, pad + 1):
            for dz in range(-pad + 1, pad + 1):
                if abs(dx) + abs(dz) > pad * 2 - 3:
                    continue
                blk = "snow_block" if (y == base_y or abs(dx) == pad or abs(dz) == pad) else "packed_ice"
                world.set(cx + dx, y, cz + dz, blk, ZONE)

    # 2) Central Hall & Steep Snow-Capped Gothic Front Gable (facing +Z South)
    hall_w = 5   # x in [cx-5 .. cx+5]
    hall_z0, hall_z1 = cz - 4, cz + 5
    wall_h = 8

    for y in range(base_y + 1, base_y + wall_h + 1):
        for x in range(cx - hall_w, cx + hall_w + 1):
            for z in range(hall_z0, hall_z1 + 1):
                on_x = x in (cx - hall_w, cx + hall_w)
                on_z = z in (hall_z0, hall_z1)
                if not (on_x or on_z):
                    world.set(x, y, z, "air", ZONE)
                    continue
                rel_y = y - base_y
                # Arched front entrance doorway on South wall (z == hall_z1)
                if z == hall_z1 and abs(x - cx) <= 1 and rel_y <= 4:
                    if rel_y == 4 and abs(x - cx) == 1:
                        world.set(x, y, z, "blue_ice", ZONE)
                    else:
                        world.set(x, y, z, "air", ZONE)
                    continue
                # Flanking narrow gothic glass slits on front & sides
                if on_z and abs(x - cx) == 3 and 2 <= rel_y <= 5:
                    world.set(x, y, z, "blue_stained_glass", ZONE)
                elif on_x and (z - cz) in (-2, 2) and 2 <= rel_y <= 6:
                    world.set(x, y, z, "light_blue_stained_glass", ZONE)
                else:
                    blk = "blue_ice" if (on_x and on_z) or rel_y == 1 else "packed_ice"
                    world.set(x, y, z, blk, ZONE)

    # Recessed dark interior floor + glowing ice core inside doorway for depth
    for x in range(cx - hall_w + 1, cx + hall_w):
        for z in range(hall_z0 + 1, hall_z1):
            world.set(x, base_y, z, "blue_ice" if (x + z) % 2 == 0 else "packed_ice", ZONE)
    # Dark framing immediately behind entrance arch so doorway reads crisp dark like reference
    for y in range(base_y + 1, base_y + 5):
        for dx in (-1, 0, 1):
            world.set(cx + dx, y, hall_z1 - 2, "dark_prismarine", ZONE)

    # Steep Snow-Trimmed Gothic Front Gable Roof (running N-S along hall_z0..hall_z1)
    roof_base = base_y + wall_h + 1
    for step in range(hall_w + 2):
        y = roof_base + step
        half_span = hall_w + 1 - step
        if half_span < 0:
            break
        for z in range(hall_z0 - 1, hall_z1 + 2):
            is_gable_face = z in (hall_z0, hall_z1)
            is_overhang = z in (hall_z0 - 1, hall_z1 + 1)
            if half_span == 0:
                world.set(cx, y, z, "snow_block", ZONE)
                if is_overhang:
                    world.slab(cx, y + 1, z, "quartz", "bottom", ZONE)
            else:
                # Crisp white snow roof slopes with overhanging quartz stair trim on front/back gables
                for side in (-1, 1):
                    rx = cx + side * half_span
                    if is_overhang:
                        world.stair(rx, y, z, "quartz", "west" if side > 0 else "east", "bottom", ZONE)
                    else:
                        world.set(rx, y, z, "snow_block", ZONE)
                        # Inner backing under slope
                        if half_span >= 1:
                            world.set(cx + side * (half_span - 1), y, z, "packed_ice" if is_gable_face else "blue_ice", ZONE)
                # Fill gable triangle on front & back walls
                if is_gable_face and half_span >= 2:
                    for gx in range(cx - half_span + 1, cx + half_span):
                        blk = "light_blue_stained_glass" if (gx == cx and step in (1, 2)) else "packed_ice"
                        world.set(gx, y, z, blk, ZONE)

    # 3) Grand Central Hero Spire Keep (rising directly behind the front gable!)
    _spire_tower(
        world,
        cx=cx,
        base_y=base_y + 8,
        cz=cz - 2,
        half_w=3,
        shaft_h=11,
        spire_h=18,
        has_gallery=True,
    )

    # 4) Flanking Tall Gothic Turrets (West & East of the central keep)
    _spire_tower(
        world,
        cx=cx - 7,
        base_y=base_y + 1,
        cz=cz - 1,
        half_w=2,
        shaft_h=11,
        spire_h=12,
        has_gallery=True,
    )
    _spire_tower(
        world,
        cx=cx + 7,
        base_y=base_y + 1,
        cz=cz - 1,
        half_w=2,
        shaft_h=11,
        spire_h=12,
        has_gallery=True,
    )

    # 5) Rear Corner Mini-Turrets for full 360-degree silhouette
    _spire_tower(
        world,
        cx=cx - 6,
        base_y=base_y + 1,
        cz=cz - 6,
        half_w=2,
        shaft_h=9,
        spire_h=9,
        has_gallery=True,
    )
    _spire_tower(
        world,
        cx=cx + 6,
        base_y=base_y + 1,
        cz=cz - 6,
        half_w=2,
        shaft_h=9,
        spire_h=9,
        has_gallery=True,
    )

    # 6) Front Crenelated Courtyard Curtain Walls & Corner Bastions (framing the entrance!)
    front_z = cz + 7
    for x in range(cx - 7, cx + 8):
        if abs(x - cx) <= 2:
            continue  # Open for grand front stairs
        for y in range(base_y, base_y + 4):
            blk = "blue_ice" if (x - cx) % 2 == 0 else "packed_ice"
            world.set(x, y, front_z, blk, ZONE)
        if (x - cx) % 2 == 0:
            world.set(x, base_y + 4, front_z, "snow_block", ZONE)
        else:
            world.slab(x, base_y + 4, front_z, "quartz", "bottom", ZONE)

    # Side courtyard walls connecting front bastions back to flanking turrets
    for side in (-7, 7):
        wx = cx + side
        for z in range(cz + 1, front_z + 1):
            for y in range(base_y, base_y + 4):
                blk = "blue_ice" if z % 2 == 0 else "packed_ice"
                world.set(wx, y, z, blk, ZONE)
            if z % 2 == 0:
                world.set(wx, base_y + 4, z, "snow_block", ZONE)

        # Front corner miniature bastion caps
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for y in range(base_y, base_y + 5):
                    world.set(wx + dx, y, front_z + dz, "blue_ice" if abs(dx) == 1 and abs(dz) == 1 else "packed_ice", ZONE)
                if abs(dx) == 1 and abs(dz) == 1:
                    world.set(wx + dx, base_y + 5, front_z + dz, "snow_block", ZONE)

    # 7) Grand Front Staircase descending from doorway (z = cz+5) down to plaza (z = cz+10)
    for step in range(4):
        sy = base_y - step
        sz = cz + 6 + step
        for dx in range(-2, 3):
            # Solid snow/ice backing under each stair step
            for fy in range(1, sy):
                world.set(cx + dx, fy, sz, "snow_block", ZONE)
            if abs(dx) == 2:
                world.set(cx + dx, sy, sz, "packed_ice", ZONE)
                world.set(cx + dx, sy + 1, sz, "snow_block", ZONE)
            else:
                world.stair(cx + dx, sy, sz, "quartz", "north", "bottom", ZONE)
