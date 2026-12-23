"""Section 01: ~48-block diameter Frozen Ravine Skygen Island base, stained-glass encasement & walkable cracked-ice ravine.

Design:
- 3-lobe organic ~48-block diameter floating island (West/Citadel lobe, South-Central front lobe, East/Grove lobe)
  inspired by the triple-cone frozen island silhouette.
- Darker-blue solid core (blue_ice -> blue_concrete/blue_terracotta -> dark_prismarine/cyan_terracotta -> deepslate/black_concrete)
  wrapped in a 1-block translucent stained-glass encasement shell (blue/cyan/light_blue/gray/black stained glass).
- Crisp snow_block cap at y=0 with natural 1-3 block hanging snow overhangs around the rim and a gentle y=1 Citadel plateau.
- Purely cosmetic S-curved central ravine (no tunnels, watertight deep walls down to y=-14 with recessed glacial glow)
  topped with a 100% solid, fully walkable cracked-ice & stained-glass surface at y=0.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld, fbm_2d, value_noise_2d

ZONE = "01_Island_Base_Ravine"

# Three primary stalactite lobes matching the triple-cone reference silhouette
# (cx, cz, radius, tip_depth)
LOBES = [
    (-11.0, -5.0, 13.5, 34.0),   # West / NW Citadel Lobe
    (-0.5, 13.0, 10.5, 39.0),    # South-Central Front Spire Lobe (deepest)
    (11.5, -2.5, 12.8, 33.0),    # East / NE Grove Lobe
    (-1.0, -7.5, 10.0, 22.0),    # North-Central connecting bridge mass
    (0.0, 3.0, 10.5, 25.0),      # Central ravine-cradle mass
]

# Secondary vertical stalactite teeth around the underside for natural pointy silhouettes
TEETH = [
    (-18.5, -1.0, 5.2, 24.0),
    (-14.0, 5.5, 5.5, 25.0),
    (-6.0, -14.5, 5.4, 21.0),
    (6.5, -12.5, 5.5, 22.0),
    (18.0, 3.0, 5.2, 23.0),
    (8.5, 9.5, 5.4, 24.0),
    (-7.5, 13.5, 4.8, 22.0),
]


def ravine_center_x(z: float) -> float:
    """S-curved centerline of the central cosmetic ravine."""
    return -0.5 + 2.8 * math.sin((z + 1.5) * 0.17) + 0.9 * math.cos(z * 0.09)


def ravine_half_width(z: float) -> float:
    """Half-width of the central ravine (tapers at N and S ends, widens in center)."""
    if z < -16.5 or z > 14.5:
        return 0.0
    # Smooth taper at both ends
    t_north = min(1.0, max(0.0, (z + 16.5) / 5.5))
    t_south = min(1.0, max(0.0, (14.5 - z) / 5.5))
    taper = min(t_north, t_south)
    # Organic width wobble
    wobble = 0.75 * math.sin(z * 0.42) + 0.45 * math.cos(z * 0.23)
    return (2.3 + 1.9 * taper + wobble * taper)


def is_in_ravine(x: int, z: int) -> tuple[bool, float, float]:
    """Returns (in_ravine, signed_dist_from_edge, normalized_center_closeness)."""
    hw = ravine_half_width(float(z))
    if hw <= 0.5:
        return (False, 99.0, 0.0)
    cx = ravine_center_x(float(z))
    # Jagged edge noise
    edge_n = (value_noise_2d(x * 0.38, z * 0.38, seed=71) - 0.5) * 1.4
    dist = abs(x - cx) - (hw + edge_n)
    if dist < 0.0:
        norm = max(0.0, min(1.0, 1.0 - abs(x - cx) / max(1.0, hw + edge_n)))
        return (True, dist, norm)
    return (False, dist, 0.0)


def _cone_depth_at(x: int, z: int) -> float:
    """Returns positive downward depth of the solid island core at (x, z), or <= 0 if outside."""
    best_depth = -10.0

    # Primary lobes with faceted pointy stalactite profiles
    for cx, cz, rad, tip_d in LOBES:
        dx = x - cx
        dz = z - cz
        dist = math.hypot(dx, dz)
        angle = math.atan2(dz, dx)
        # Organic scalloped radius & vertical fluting
        rad_mod = rad * (
            1.0
            + 0.11 * math.sin(angle * 3.0 + cx * 0.2)
            + 0.07 * math.cos(angle * 5.0 - cz * 0.2)
            + 0.14 * (fbm_2d(x * 0.09, z * 0.09, octaves=3, seed=13) - 0.5)
        )
        if dist < rad_mod:
            u = 1.0 - (dist / rad_mod)  # 0 at rim, 1 at center
            # Steep pointy stalactite curve: drops sharply near center, crisp ledges near rim
            flute = 1.0 + 0.12 * math.sin(angle * 7.0 + dist * 0.35)
            d = tip_d * (u ** 1.38) * flute + 2.2 * (u ** 0.35)
            if d > best_depth:
                best_depth = d

    # Secondary stalactite teeth
    for cx, cz, rad, tip_d in TEETH:
        dist = math.hypot(x - cx, z - cz)
        if dist < rad:
            u = 1.0 - (dist / rad)
            d = tip_d * (u ** 1.55) + 1.5 * (u ** 0.4)
            if d > best_depth:
                best_depth = d

    if best_depth <= 0.0:
        return 0.0

    # Vertical crag noise so undersides feel hand-sculpted
    crag = (fbm_2d(x * 0.21, z * 0.21, octaves=2, seed=41) - 0.5) * 4.2
    return max(1.0, best_depth + crag)


def _core_block(x: int, y: int, z: int, max_depth: float) -> str:
    """Darker-blue glacial core palette transitioning from blue_ice near top to deep slate/black tips."""
    n = (fbm_2d(x * 0.18 + y * 0.07, z * 0.18 - y * 0.05, octaves=2, seed=29) - 0.5) * 3.5
    eff_y = y + n

    if eff_y >= -2.5:
        return "blue_ice" if ((x + z) % 5 != 0) else "packed_ice"
    if eff_y >= -8.5:
        return "blue_ice" if (n > 0.35) else "blue_concrete"
    if eff_y >= -15.5:
        return "blue_concrete" if (n > -0.25) else "blue_terracotta"
    if eff_y >= -22.5:
        return "dark_prismarine" if (n > 0.15) else "cyan_terracotta"
    if eff_y >= -28.5:
        return "deepslate" if (n > -0.2) else "blue_terracotta"
    return "black_concrete" if (eff_y < -31.5) else "deepslate"


def _glass_shell_block(x: int, y: int, z: int) -> str:
    """Translucent stained-glass casing wrapping the darker-blue core."""
    n = (value_noise_2d(x * 0.25 + y * 0.1, z * 0.25, seed=53) - 0.5) * 4.0
    eff_y = y + n
    if eff_y >= -6.5:
        return "blue_stained_glass" if (n < 0.7) else "light_blue_stained_glass"
    if eff_y >= -15.5:
        return "blue_stained_glass" if (n > -0.2) else "cyan_stained_glass"
    if eff_y >= -24.5:
        return "cyan_stained_glass" if (n > 0.3) else "blue_stained_glass"
    if eff_y >= -30.5:
        return "gray_stained_glass" if (n < 0.2) else "blue_stained_glass"
    return "black_stained_glass"


def _cracked_ice_top_block(x: int, z: int, center_closeness: float) -> str:
    """Walkable cracked-ice surface at y=0 over the ravine: translucent glass fissures + solid ice plates."""
    # Crisp angular crack lines using multi-frequency interference
    c1 = abs(math.sin(x * 0.55 + z * 0.32 + value_noise_2d(x * 0.2, z * 0.2, seed=91) * 2.2))
    c2 = abs(math.cos(x * 0.28 - z * 0.61 + value_noise_2d(x * 0.25, z * 0.25, seed=97) * 2.0))
    is_crack = (c1 < 0.24) or (c2 < 0.22)

    # Central deep spine crack so you can clearly peer into the chasm along the whole ravine
    if center_closeness > 0.72:
        if is_crack or ((x + z) % 3 != 0):
            return "cyan_stained_glass" if (c1 < 0.35) else "blue_stained_glass"
        return "ice"

    if is_crack:
        return "light_blue_stained_glass" if (center_closeness < 0.45) else "cyan_stained_glass"

    # Unbroken ice plates between cracks
    if center_closeness < 0.22:
        return "blue_ice" if ((x * 3 + z) % 4 != 0) else "packed_ice"
    return "ice" if ((x + z * 2) % 3 == 0) else "packed_ice"


def is_citadel_plateau(x: int, z: int) -> bool:
    """Gentle y=1 snow plateau on the West/NW lobe for the Gothic Ice Citadel."""
    dx = (x + 13.0) / 8.2
    dz = (z + 7.0) / 8.0
    r2 = dx * dx + dz * dz
    n = (value_noise_2d(x * 0.22, z * 0.22, seed=103) - 0.5) * 0.22
    return (r2 + n) <= 1.0


def build(world: VoxelWorld) -> None:
    min_x, max_x = world.bounds_x
    min_y, max_y = world.bounds_y
    min_z, max_z = world.bounds_z

    # Step 1: Compute depth map for all (x, z) inside the ~48-block footprint
    depth_map: dict[tuple[int, int], int] = {}
    for x in range(min_x + 1, max_x):
        for z in range(min_z + 1, max_z):
            d = _cone_depth_at(x, z)
            if d >= 1.5:
                depth_map[(x, z)] = min(int(round(d)), abs(min_y) - 2)

    # Step 2: Populate solid darker-blue core for all island columns
    core_cells: set[tuple[int, int, int]] = set()
    for (x, z), depth in depth_map.items():
        # Top snow cap at y=0
        world.set(x, 0, z, "snow_block", ZONE)
        core_cells.add((x, 0, z))

        # Underside darker-blue core from y=-1 down to -depth
        for y in range(-1, -depth - 1, -1):
            blk = _core_block(x, y, z, float(depth))
            world.set(x, y, z, blk, ZONE)
            core_cells.add((x, y, z))

    # Step 3: Natural snow overhangs draping down 1-2 blocks on outer perimeter rim
    for (x, z), depth in depth_map.items():
        is_rim = any((x + dx, z + dz) not in depth_map for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if is_rim:
            hang = 1 + int(value_noise_2d(x * 0.45, z * 0.45, seed=117) * 2.2)
            for hy in range(-1, -hang - 1, -1):
                if (x, hy, z) in core_cells:
                    world.set(x, hy, z, "snow_block", ZONE)

    # Step 4: Encase the entire solid underside (y <= -2) in a 1-block translucent stained-glass shell!
    # This produces the exact crystalline encased look from all 4 reference images.
    glass_candidates: set[tuple[int, int, int]] = set()
    for (x, y, z) in core_cells:
        if y > -2:
            continue
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
            nx, ny, nz = x + dx, y + dy, z + dz
            if (nx, ny, nz) not in core_cells and world.in_bounds(nx, ny, nz) and ny <= -2:
                glass_candidates.add((nx, ny, nz))

    for (gx, gy, gz) in glass_candidates:
        world.set(gx, gy, gz, _glass_shell_block(gx, gy, gz), ZONE)

    # Step 5: Carve the purely cosmetic central ravine (NO tunnels, watertight walls, walkable cracked-ice top!)
    ravine_cells: set[tuple[int, int]] = set()
    for (x, z), depth in depth_map.items():
        in_rav, signed_d, norm = is_in_ravine(x, z)
        if not in_rav:
            continue
        # Ensure we stay safely inside the island (at least 3 blocks of solid core beneath ravine floor)
        # Never punch through the bottom or side of the island!
        if depth < 8:
            continue
        ravine_cells.add((x, z))
        # Ravine depth tapers cleanly from walls (y=-4) to center chasm (y=-14), strictly above -depth + 4
        target_floor = -int(round(4.0 + 10.5 * (norm ** 0.72)))
        safe_floor = max(target_floor, -depth + 4)
        if safe_floor > -3:
            safe_floor = -3

        # Clear interior air from y=-1 down to safe_floor + 1 (purely vertical chasm, zero tunnels)
        for y in range(-1, safe_floor, -1):
            world.clear(x, y, z)

        # Chasm floor: dark abyssal deepslate/blue_concrete with subtle glowing glacial core at deepest spine
        if norm > 0.62 and safe_floor <= -10:
            world.set(x, safe_floor - 1, z, "sea_lantern", ZONE)
            world.set(x, safe_floor, z, "blue_stained_glass", ZONE)
        else:
            world.set(x, safe_floor, z, "deepslate" if (norm > 0.35) else "blue_concrete", ZONE)

        # Short hanging icicle teeth along inner ravine walls (y=-1..-3) for visual drama when looking down
        if 0.12 < norm < 0.38 and ((x * 7 + z * 13) % 5 == 0):
            icicle_len = 1 + ((x + z) % 2)
            for iy in range(-1, -1 - icicle_len, -1):
                if iy > safe_floor + 1:
                    world.set(x, iy, z, "packed_ice" if iy == -1 else "light_blue_stained_glass", ZONE)

        # Fully walkable cracked-ice top layer at y=0 (100% solid coverage!)
        world.set(x, 0, z, _cracked_ice_top_block(x, z, norm), ZONE)

    # Step 6: Reinforce ravine inner walls so there are zero air gaps or side tunnels
    for (x, z) in ravine_cells:
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, nz = x + dx, z + dz
            if (nx, nz) not in ravine_cells and (nx, nz) in depth_map:
                # Crisp icy ravine rim along the bank at y=0
                if world.get(nx, 0, nz) == "snow_block":
                    if (nx + nz) % 3 == 0:
                        world.set(nx, 0, nz, "packed_ice", ZONE)
                # Ensure dark glacial wall down the bank
                max_d = depth_map[(nx, nz)]
                for wy in range(-1, max(-15, -max_d + 2), -1):
                    if world.get(nx, wy, nz) is None:
                        world.set(nx, wy, nz, "blue_concrete" if wy > -7 else "deepslate", ZONE)

    # Step 7: Gentle y=1 snow plateau for the West/NW Gothic Ice Citadel + subtle snowy paths
    for (x, z) in depth_map:
        if (x, z) in ravine_cells:
            continue
        if is_citadel_plateau(x, z):
            # Keep a clean 2-block margin from the ravine
            in_rav_near, signed_d, _ = is_in_ravine(x, z)
            if not in_rav_near and signed_d > 1.8:
                world.set(x, 1, z, "snow_block", ZONE)
                # Subtle stepped snow_layer / quartz_slab transitions at plateau rim are handled cleanly by stairs

    # Subtle flush icy walkways (packed_ice / blue_ice at y=0) linking Citadel plaza, Gazebo, Gens, and Frost Trees
    path_nodes = [
        ((-6, -6), (-9, 4)),    # Citadel front -> Gazebo
        ((-9, 4), (-9, 10)),    # Gazebo -> West Gen
        ((-6, -6), (0, -3)),    # Citadel -> Ravine center crossing
        ((0, -3), (9, -1)),     # Ravine crossing -> East Gen
        ((9, -1), (13, -6)),    # East Gen -> Hero Tree 1
        ((9, -1), (15, 3)),     # East Gen -> Hero Tree 2
        ((-5, 3), (4, 4)),      # Secondary southern ravine crossing
    ]
    for (x0, z0), (x1, z1) in path_nodes:
        steps = max(abs(x1 - x0), abs(z1 - z0)) * 2 + 1
        for i in range(steps + 1):
            t = i / max(1, steps)
            px = int(round(x0 + (x1 - x0) * t))
            pz = int(round(z0 + (z1 - z0) * t))
            for ox in (-1, 0, 1):
                for oz in (-1, 0, 1):
                    if abs(ox) + abs(oz) > 1:
                        continue
                    tx, tz = px + ox, pz + oz
                    if (tx, tz) in depth_map and (tx, tz) not in ravine_cells and world.get(tx, 1, tz) is None:
                        if (tx * 5 + tz * 3) % 4 != 0:
                            world.set(tx, 0, tz, "packed_ice" if (tx + tz) % 2 == 0 else "blue_ice", ZONE)
