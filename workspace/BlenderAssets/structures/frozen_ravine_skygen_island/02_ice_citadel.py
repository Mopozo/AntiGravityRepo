"""Section 02: Independent 4-Tower Ice Citadel & Ice Gazebo Pavilion.

Built as an independent, focused architectural structure anchored on the West/NW plateau:
- Shaped after classic medieval fortress/keep architecture (4 distinct corner towers with flared
  buttressed bases, corbeled overhanging machicolations & crenelated battlements, stepped asymmetric
  heights, pitched rear hall gable roof, elevated front balcony terrace above the arched East gatehouse,
  conical main spire with fluttering ice-blue pennant flag), rendered in our glacial ice palette.
- Companion 5x5 Ice Gazebo Pavilion on the West plaza overlooking the central ravine.
"""
from __future__ import annotations

from voxel_core import VoxelWorld

ZONE = "02_Ice_Citadel"


def _build_conical_spire(
    world: VoxelWorld,
    cx: int,
    cz: int,
    base_y: int,
    half_w: int,
    height: int,
    add_flag: bool = False,
) -> None:
    """Steep tapered conical/stepped ice spire with snow/quartz ribs and optional fluttering pennant."""
    for dy in range(height):
        y = base_y + dy
        t = dy / max(1, height - 1)
        r = max(0, int(round(half_w * ((1.0 - t) ** 1.15))))
        if r == 0:
            blk = "blue_ice" if dy < height - 2 else "packed_ice"
            world.set(cx, y, cz, blk, ZONE)
            continue

        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if r >= 2 and abs(dx) == r and abs(dz) == r:
                    continue
                is_edge = (abs(dx) == r or abs(dz) == r)
                if not is_edge:
                    if dy <= 1 or r <= 1:
                        world.set(cx + dx, y, cz + dz, "packed_ice", ZONE)
                    continue
                if (abs(dx) == r and dz == 0) or (abs(dz) == r and dx == 0):
                    world.set(cx + dx, y, cz + dz, "snow_block" if dy % 2 == 0 else "packed_ice", ZONE)
                else:
                    world.set(cx + dx, y, cz + dz, "blue_ice" if dy % 2 == 0 else "packed_ice", ZONE)

    tip_y = base_y + height
    world.set(cx, tip_y, cz, "prismarine_wall", ZONE)
    if add_flag:
        # Tall mast + fluttering icy-blue/white pennant blowing East (+X)
        world.set(cx, tip_y + 1, cz, "prismarine_wall", ZONE)
        world.set(cx, tip_y + 2, cz, "prismarine_wall", ZONE)
        world.set(cx, tip_y + 3, cz, "end_rod", ZONE)
        # Wave-shaped 6-connected pennant banner
        world.set(cx + 1, tip_y + 2, cz, "blue_wool", ZONE)
        world.set(cx + 1, tip_y + 1, cz, "blue_wool", ZONE)
        world.set(cx + 2, tip_y + 2, cz, "light_blue_wool", ZONE)
        world.set(cx + 2, tip_y + 1, cz + 1, "blue_wool", ZONE)
        world.set(cx + 2, tip_y + 2, cz + 1, "light_blue_wool", ZONE)
        world.set(cx + 3, tip_y + 2, cz + 1, "white_wool", ZONE)
    else:
        world.set(cx, tip_y + 1, cz, "end_rod", ZONE)


def _build_corner_tower(
    world: VoxelWorld,
    cx: int,
    cz: int,
    y0: int,
    shaft_top: int,
    spire_h: int = 0,
    add_flag: bool = False,
    outward_x: int = 0,
    outward_z: int = 0,
) -> None:
    """3x3 medieval-shaped corner tower with flared base buttresses, arrow slits,
    5x5 corbeled overhanging machicolation battlements, and optional conical spire or open deck.
    """
    # 1. Solid foundation plinth down to island terrain
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            for fy in range(y0 - 2, y0 + 1):
                if world.get(cx + dx, fy, cz + dz) is None:
                    world.set(cx + dx, fy, cz + dz, "blue_ice", ZONE)

    # 2. Flared base buttresses on outward-facing sides (matching classic keep base silhouette)
    buttress_dirs = []
    if outward_x != 0:
        buttress_dirs.append((outward_x * 2, 0, "west" if outward_x > 0 else "east"))
    if outward_z != 0:
        buttress_dirs.append((0, outward_z * 2, "north" if outward_z > 0 else "south"))
    for bdx, bdz, stair_face in buttress_dirs:
        bx, bz = cx + bdx, cz + bdz
        for fy in range(y0 - 1, y0 + 2):
            world.set(bx, fy, bz, "blue_ice", ZONE)
        world.stair(bx, y0 + 2, bz, "quartz", stair_face, "bottom", ZONE)

    # 3. 3x3 Tower shaft with corner quoins, recessed arrow slits, and interior glow
    for y in range(y0 + 1, shaft_top + 1):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if dx == 0 and dz == 0:
                    if y in (shaft_top - 2, shaft_top - 3):
                        world.set(cx, y, cz, "sea_lantern", ZONE)
                    else:
                        world.clear(cx, y, cz)
                    continue
                is_corner = (abs(dx) == 1 and abs(dz) == 1)
                if is_corner:
                    blk = "blue_ice" if (y % 3 != 0) else "packed_ice"
                    world.set(cx + dx, y, cz + dz, blk, ZONE)
                else:
                    # Narrow recessed arrow-slit windows near upper shaft
                    if y in (shaft_top - 3, shaft_top - 2):
                        world.set(cx + dx, y, cz + dz, "light_blue_stained_glass", ZONE)
                    elif y == shaft_top:
                        world.set(cx + dx, y, cz + dz, "snow_block", ZONE)
                    else:
                        world.set(cx + dx, y, cz + dz, "packed_ice" if (y % 2 == 1) else "blue_ice", ZONE)

    # 4. Corbelled +1 overhanging machicolation ring at shaft_top (5x5 outer collar)
    corbel_y = shaft_top
    for d in (-1, 0, 1):
        world.stair(cx + d, corbel_y, cz - 2, "quartz", "south", "top", ZONE)
        world.stair(cx + d, corbel_y, cz + 2, "quartz", "north", "top", ZONE)
        world.stair(cx - 2, corbel_y, cz + d, "quartz", "east", "top", ZONE)
        world.stair(cx + 2, corbel_y, cz + d, "quartz", "west", "top", ZONE)
    for cdx in (-2, 2):
        for cdz in (-2, 2):
            world.slab(cx + cdx, corbel_y, cz + cdz, "quartz", "top", ZONE)

    # 5. Overhanging 5x5 battlement deck + alternating crenelations (shaft_top + 1..2)
    deck_y = shaft_top + 1
    merlon_y = shaft_top + 2
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            is_outer = (abs(dx) == 2 or abs(dz) == 2)
            if is_outer:
                world.set(cx + dx, deck_y, cz + dz, "packed_ice" if (abs(dx) + abs(dz)) % 2 == 0 else "blue_ice", ZONE)
                # Classic medieval merlons at corners and midpoints (every even sum)
                if (dx + dz) % 2 == 0:
                    world.set(cx + dx, merlon_y, cz + dz, "snow_block" if (abs(dx) == 2 and abs(dz) == 2) else "packed_ice", ZONE)
                    if abs(dx) == 2 and abs(dz) == 2:
                        world.slab(cx + dx, merlon_y + 1, cz + dz, "quartz", "bottom", ZONE)
                else:
                    world.slab(cx + dx, merlon_y, cz + dz, "quartz", "bottom", ZONE)
            else:
                world.set(cx + dx, deck_y, cz + dz, "snow_block" if (dx == 0 and dz == 0) else "packed_ice", ZONE)

    # 6. Roof treatment: either conical/stepped spire or open watch-deck with lantern
    if spire_h > 0:
        _build_conical_spire(world, cx, cz, deck_y + 1, half_w=1 if spire_h <= 5 else 2, height=spire_h, add_flag=add_flag)
    else:
        # Open medieval watchtower deck with central glowing soul lantern pedestal
        world.set(cx, deck_y + 1, cz, "prismarine_wall", ZONE)
        world.lantern(cx, deck_y + 2, cz, soul=True, hanging=False, zone=ZONE)


def _build_citadel(world: VoxelWorld) -> None:
    """Independent 4-Tower Ice Citadel anchored at (-13, 1, -7), facing East (+X) toward the ravine."""
    cx, cz = -13, -7
    y_floor = 2  # Citadel interior floor on top of y=1 plateau

    # 1. Foundation plinth (x in [-17..-9], z in [-11..-3]) anchored solidly to plateau/terrain
    for x in range(cx - 4, cx + 5):
        for z in range(cz - 4, cz + 5):
            for fy in range(0, y_floor):
                world.set(x, fy, z, "blue_ice" if (abs(x - cx) == 4 or abs(z - cz) == 4) else "packed_ice", ZONE)
            is_border = (abs(x - cx) == 4 or abs(z - cz) == 4)
            if is_border or (x - cx) == 0 or (z - cz) == 0:
                world.set(x, y_floor, z, "blue_ice", ZONE)
            else:
                world.set(x, y_floor, z, "packed_ice" if ((x + z) % 2 == 0) else "snow_block", ZONE)

    # Clear interior hall air (y=3..8)
    world.clear_box(cx - 3, y_floor + 1, cz - 3, cx + 3, y_floor + 6, cz + 3)

    # 2. Curtain walls (y=3..8) with recessed lancet windows, belt courses, and East gate opening
    wall_top = y_floor + 6  # y = 8
    for y in range(y_floor + 1, wall_top + 1):
        for x in range(cx - 4, cx + 5):
            for z in range(cz - 4, cz + 5):
                on_x = abs(x - cx) == 4
                on_z = abs(z - cz) == 4
                if not (on_x or on_z):
                    continue
                dx = x - cx
                dz = z - cz

                # Leave grand East arched entrance opening (x == cx+4, dz in [-1..1], y in [3..6])
                if x == cx + 4 and abs(dz) <= 1 and y <= y_floor + 4:
                    continue

                if (dx == 0 or dz == 0) and (y_floor + 2 <= y <= y_floor + 4):
                    world.set(x, y, z, "light_blue_stained_glass", ZONE)
                elif y in (y_floor + 3, wall_top):
                    world.set(x, y, z, "snow_block", ZONE)
                else:
                    world.set(x, y, z, "packed_ice" if (y % 2 == 1) else "blue_ice", ZONE)

    # 3. Elevated East Balcony Terrace & Overhanging Gatehouse Battlement (x in [cx..cx+4], y=9..10)
    # Directly inspired by the raised front courtyard terrace in the medieval keep references
    deck_y = wall_top + 1  # y = 9
    for x in range(cx - 4, cx + 5):
        for z in range(cz - 4, cz + 5):
            world.set(x, deck_y, z, "packed_ice" if ((x + z) % 2 == 0) else "snow_block", ZONE)

    # Overhanging crenelated gatehouse parapet on East face (x = cx + 5, z in [cz-2..cz+2])
    for dz in (-2, -1, 0, 1, 2):
        world.stair(cx + 5, wall_top, cz + dz, "quartz", "west", "top", ZONE)
        world.set(cx + 5, deck_y, cz + dz, "blue_ice", ZONE)
        if dz % 2 == 0:
            world.set(cx + 5, deck_y + 1, cz + dz, "snow_block", ZONE)
        else:
            world.slab(cx + 5, deck_y + 1, cz + dz, "quartz", "bottom", ZONE)

    # Curtain wall battlements on N and S walls between front & rear towers
    for dx in (-2, -1, 0, 1, 2):
        for side_z, sface in ((cz - 4, "south"), (cz + 4, "north")):
            if dx % 2 == 0:
                world.set(cx + dx, deck_y + 1, side_z, "packed_ice", ZONE)
                world.slab(cx + dx, deck_y + 2, side_z, "quartz", "bottom", ZONE)
            else:
                world.slab(cx + dx, deck_y + 1, side_z, "quartz", "bottom", ZONE)

    # 4. Pitched Rear Hall Gable Roof tucked between the West & Central Keep (x in [cx-4..cx], z in [cz-3..cz+3])
    # Echoes the pitched timber-style hall roof tucked behind the front terrace in references 1, 2, and 4
    hall_y0 = deck_y + 1  # y = 10
    for y_off in range(4):
        y = hall_y0 + y_off
        z_span = 3 - y_off
        for x in range(cx - 3, cx + 1):
            for dz in range(-z_span, z_span + 1):
                if abs(dz) == z_span:
                    # Sloped stair eaves on North & South faces
                    if dz < 0:
                        world.stair(x, y, cz + dz, "quartz" if x in (cx - 3, cx) else "prismarine_brick", "south", "bottom", ZONE)
                    elif dz > 0:
                        world.stair(x, y, cz + dz, "quartz" if x in (cx - 3, cx) else "prismarine_brick", "north", "bottom", ZONE)
                    else:
                        world.set(x, y, cz, "snow_block", ZONE)
                elif x in (cx - 3, cx):
                    # Gable end walls with upper lancet window facing East terrace
                    if x == cx and dz == 0 and y_off in (0, 1):
                        world.set(x, y, cz, "light_blue_stained_glass", ZONE)
                    else:
                        world.set(x, y, cz + dz, "blue_ice" if y_off % 2 == 0 else "packed_ice", ZONE)
                else:
                    # Solid roof backing so no interior sky holes exist
                    if y_off == 0 or abs(dz) == z_span - 1:
                        world.set(x, y, cz + dz, "packed_ice", ZONE)
    # Crisp ridge crest along the pitched hall roof
    for x in range(cx - 3, cx + 1):
        world.slab(x, hall_y0 + 4, cz, "quartz", "bottom", ZONE)

    # 5. Grand East Entrance Archway & Stepped Staircase down to plaza (x = cx+4..cx+7)
    # Arched gate lintel
    world.stair(cx + 4, y_floor + 4, cz - 1, "quartz", "north", "top", ZONE)
    world.stair(cx + 4, y_floor + 4, cz + 1, "quartz", "south", "top", ZONE)
    world.slab(cx + 4, y_floor + 4, cz, "quartz", "top", ZONE)
    # Flanking lantern pedestals outside gate
    for dz in (-2, 2):
        world.set(cx + 5, y_floor, cz + dz, "blue_ice", ZONE)
        world.set(cx + 5, y_floor + 1, cz + dz, "prismarine_wall", ZONE)
        world.lantern(cx + 5, y_floor + 2, cz + dz, soul=True, hanging=False, zone=ZONE)

    # Stepped staircase from y=2 down to plaza y=0
    for dz in (-1, 0, 1):
        world.set(cx + 4, y_floor, cz + dz, "packed_ice", ZONE)
        world.stair(cx + 5, y_floor, cz + dz, "quartz", "west", "bottom", ZONE)
        world.set(cx + 5, y_floor - 1, cz + dz, "blue_ice", ZONE)
        world.stair(cx + 6, y_floor - 1, cz + dz, "quartz", "west", "bottom", ZONE)
        world.set(cx + 6, 0, cz + dz, "packed_ice", ZONE)
    for dz in (-2, 2):
        world.slab(cx + 6, y_floor, cz + dz, "quartz", "bottom", ZONE)
        world.set(cx + 6, y_floor - 1, cz + dz, "blue_ice", ZONE)

    # 6. ALL FOUR DISTINCT CORNER TOWERS (Asymmetric Medieval Keep Silhouette)
    # NW Hero Keep Tower (tallest, conical spire + fluttering icy-blue pennant flag)
    _build_corner_tower(
        world, cx - 4, cz - 4, y_floor, shaft_top=17, spire_h=8, add_flag=True, outward_x=-1, outward_z=-1
    )
    # NE Flanking Spire Tower (tall-medium, conical spire)
    _build_corner_tower(
        world, cx + 4, cz - 4, y_floor, shaft_top=14, spire_h=5, add_flag=False, outward_x=1, outward_z=-1
    )
    # SW Medium Spire Tower (medium, compact stepped spire)
    _build_corner_tower(
        world, cx - 4, cz + 4, y_floor, shaft_top=13, spire_h=4, add_flag=False, outward_x=-1, outward_z=1
    )
    # SE Front Watchtower (4th tower! Open overhanging crenelated battlement deck facing the ravine)
    _build_corner_tower(
        world, cx + 4, cz + 4, y_floor, shaft_top=12, spire_h=0, add_flag=False, outward_x=1, outward_z=1
    )

    # 7. Walkable Interior Furnishings (crystal chandelier + frost altar dais)
    world.chain(cx, y_floor + 5, wall_top, cz, zone=ZONE)
    world.set(cx, y_floor + 4, cz, "sea_lantern", ZONE)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        world.set(cx + dx, y_floor + 4, cz + dz, "light_blue_stained_glass_pane", ZONE)

    for dz in (-1, 0, 1):
        world.slab(cx - 3, y_floor + 1, cz + dz, "quartz", "bottom", ZONE)
    world.set(cx - 3, y_floor + 2, cz, "blue_ice", ZONE)
    world.lantern(cx - 3, y_floor + 3, cz, soul=True, hanging=False, zone=ZONE)


def _build_ice_gazebo(world: VoxelWorld) -> None:
    """Small open-air 5x5 Ice Gazebo Pavilion on the West plaza overlooking the ravine."""
    gx, gz = -10, 5
    y0 = 1

    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) == 2 and abs(dz) == 2:
                world.set(gx + dx, y0, gz + dz, "blue_ice", ZONE)
            elif abs(dx) == 2 or abs(dz) == 2:
                world.slab(gx + dx, y0, gz + dz, "quartz", "bottom", ZONE)
            else:
                world.set(gx + dx, 0, gz + dz, "packed_ice", ZONE)

    for dx in (-2, 2):
        for dz in (-2, 2):
            world.set(gx + dx, y0 + 1, gz + dz, "prismarine_wall", ZONE)
            world.set(gx + dx, y0 + 2, gz + dz, "prismarine_wall", ZONE)
            world.set(gx + dx, y0 + 3, gz + dz, "blue_ice", ZONE)

    roof_y = y0 + 3
    for d in (-1, 0, 1):
        world.stair(gx + d, roof_y, gz - 2, "quartz", "south", "top", ZONE)
        world.stair(gx + d, roof_y, gz + 2, "quartz", "north", "top", ZONE)
        world.stair(gx - 2, roof_y, gz + d, "quartz", "east", "top", ZONE)
        world.stair(gx + 2, roof_y, gz + d, "quartz", "west", "top", ZONE)

    for dx in (-1, 1):
        for dz in (-1, 1):
            world.set(gx + dx, roof_y, gz + dz, "packed_ice", ZONE)

    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            world.set(gx + dx, roof_y + 1, gz + dz, "packed_ice" if (abs(dx) + abs(dz) == 2) else "blue_ice", ZONE)
    world.set(gx, roof_y + 2, gz, "snow_block", ZONE)
    world.slab(gx, roof_y + 3, gz, "quartz", "bottom", ZONE)
    world.lantern(gx, roof_y, gz, soul=True, hanging=True, zone=ZONE)


def build(world: VoxelWorld) -> None:
    _build_citadel(world)
    _build_ice_gazebo(world)
