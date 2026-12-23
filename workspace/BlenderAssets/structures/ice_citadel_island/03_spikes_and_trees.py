"""03_Spikes_And_Trees — Dramatic sweeping outward-leaning ice spikes (front-left cluster +
mid-back castle flanking spikes + front crystal clusters) and two stylized East-lobe
frost trees with gnarled mixed-block trunks and layered icy/snowy canopies.
"""
from __future__ import annotations

import math
from voxel_core import VoxelWorld

ZONE = "03_Spikes_And_Trees"


def _ground_y(world: VoxelWorld, x: int, z: int) -> int:
    for y in range(6, -6, -1):
        if world.get(x, y, z) is not None:
            return y
    return 1


def _build_ice_spike(
    world: VoxelWorld,
    bx: float,
    by: int,
    bz: float,
    height: int,
    base_r: float,
    lean_x: float,
    lean_z: float,
    seed: float = 0.0,
) -> None:
    """Strictly 6-connected tapered faceted 3D ice spike with sunlit snow ridge & crystal shading."""
    steps = height * 2
    prev_center: tuple[int, int, int] | None = None
    for i in range(steps + 1):
        t = i / max(1, steps)
        # Subtle outward sweep curve
        cx = bx + lean_x * (t ** 1.25)
        cy = by + height * t
        cz = bz + lean_z * (t ** 1.25)
        r = max(0.35, base_r * ((1.0 - t) ** 1.15))

        ix, iy, iz = int(round(cx)), int(round(cy)), int(round(cz))

        # Guarantee strict 6-way connectivity along the spine
        if prev_center is not None:
            px, py, pz = prev_center
            while py != iy:
                py += 1 if iy > py else -1
                world.set(px, py, pz, "blue_ice", ZONE)
            while px != ix:
                px += 1 if ix > px else -1
                world.set(px, py, pz, "packed_ice", ZONE)
            while pz != iz:
                pz += 1 if iz > pz else -1
                world.set(px, py, pz, "packed_ice", ZONE)
        prev_center = (ix, iy, iz)

        ir = int(math.ceil(r))
        for dx in range(-ir, ir + 1):
            for dz in range(-ir, ir + 1):
                dist = math.hypot(dx, dz)
                if dist > r + 0.15:
                    continue
                x, y, z = ix + dx, iy, iz + dz
                # Directional shading: sunlit upper-east/north crest gets snow/packed_ice, undersides blue_ice/glass
                if t > 0.86:
                    blk = "snow_block" if t > 0.93 else "light_blue_stained_glass"
                elif dx > 0 and dz <= 0 and dist > r * 0.55 and (iy + dx) % 2 == 0:
                    blk = "snow_block"
                elif (x + y + z + int(seed * 7)) % 5 == 0 and dist > r * 0.5:
                    blk = "light_blue_stained_glass"
                elif (x * 2 + y + z) % 3 == 0:
                    blk = "blue_ice"
                else:
                    blk = "packed_ice"
                world.set(x, y, z, blk, ZONE)

    # Anchor base firmly 2 blocks into the snow terrace
    ir0 = int(math.ceil(base_r))
    for dy in (-2, -1, 0):
        for dx in range(-ir0, ir0 + 1):
            for dz in range(-ir0, ir0 + 1):
                if math.hypot(dx, dz) <= base_r + 0.2:
                    world.set(int(round(bx)) + dx, by + dy, int(round(bz)) + dz, "blue_ice" if dy < 0 else "packed_ice", ZONE)


def _crystal_cluster(world: VoxelWorld, cx: int, cz: int, scale: int = 1) -> None:
    """Small jagged ice crystal outcrop on snow lips (front-center peninsula & east rim)."""
    gy = _ground_y(world, cx, cz)
    # Center spire
    h = 3 + scale
    for dy in range(0, h + 1):
        blk = "light_blue_stained_glass" if dy == h else ("blue_ice" if dy % 2 == 0 else "packed_ice")
        world.set(cx, gy + dy, cz, blk, ZONE)
    # Surrounding stepped crystal shards (6-connected)
    for dx, dz, sh in ((1, 0, 2), (-1, 0, 2), (0, 1, 1), (0, -1, 2)):
        for dy in range(0, sh + scale):
            blk = "packed_ice" if (dx + dz + dy) % 2 == 0 else "blue_ice"
            world.set(cx + dx, gy + dy, cz + dz, blk, ZONE)


def _wood_block(x: int, y: int, z: int) -> str:
    h = (x * 19 + y * 31 + z * 43) & 7
    if h in (0, 1):
        return "stripped_spruce_wood[axis=y]"
    if h == 2:
        return "packed_mud"
    return "oak_wood[axis=y]"


def _canopy_pad(world: VoxelWorld, cx: int, cy: int, cz: int, rx: float, ry: float, rz: float) -> None:
    """Layered horizontal-billowy icy canopy pad with crisp snow cap and subtle icicle drips."""
    irx, iry, irz = int(math.ceil(rx)), int(math.ceil(ry)), int(math.ceil(rz))
    for dy in range(-iry, iry + 1):
        for dx in range(-irx, irx + 1):
            for dz in range(-irz, irz + 1):
                nx = dx / max(1.0, rx)
                ny = dy / max(1.0, ry)
                nz = dz / max(1.0, rz)
                d = nx * nx + ny * ny + nz * nz
                if d > 1.0:
                    continue
                x, y, z = cx + dx, cy + dy, cz + dz
                # Top layer gets crisp snow_block + light_blue_stained_glass rim
                if dy == iry or (ny > 0.55 and d > 0.45):
                    blk = "snow_block" if (dx + dz) % 4 != 0 else "packed_ice"
                elif d > 0.65:
                    blk = "light_blue_stained_glass" if (x + y + z) % 2 == 0 else "ice"
                elif (x + y + z) % 3 == 0:
                    blk = "blue_ice"
                else:
                    blk = "packed_ice"
                world.set(x, y, z, blk, ZONE, overwrite=False)

    # Short hanging icicle drips around the canopy rim (strictly anchored to block above)
    for dx in range(-irx, irx + 1):
        for dz in range(-irz, irz + 1):
            if (dx * 7 + dz * 13) % 9 != 0:
                continue
            r_norm = math.hypot(dx / max(1.0, rx), dz / max(1.0, rz))
            if 0.62 <= r_norm <= 0.92:
                x, z = cx + dx, cz + dz
                # Find lowest block of this canopy pad at (x, z)
                for y in range(cy - iry, cy + iry + 1):
                    if world.get(x, y, z) is not None:
                        if world.get(x, y - 1, z) is None:
                            world.set(x, y - 1, z, "light_blue_stained_glass", ZONE)
                        break


def _build_frost_tree(
    world: VoxelWorld,
    tx: int,
    tz: int,
    trunk_h: int,
    canopy_r: float,
    branches: list[tuple[int, int, int, float]],
) -> None:
    """Stylized frost tree with flared gnarled roots, mixed-block trunk, and layered icy/snowy tiers."""
    gy = _ground_y(world, tx, tz)

    # Flared roots anchored cleanly into snow
    for dx, dz in ((-2, 0), (2, 0), (0, -2), (0, 2), (-1, -1), (1, -1), (-1, 1), (1, 1)):
        rx, rz = tx + dx, tz + dz
        rgy = _ground_y(world, rx, rz)
        world.set(rx, rgy, rz, _wood_block(rx, rgy, rz), ZONE)
        if abs(dx) + abs(dz) <= 2:
            world.set(rx, rgy + 1, rz, _wood_block(rx, rgy + 1, rz), ZONE)

    # Organic leaning gnarled trunk (2x2 base tapering to 1x1 upper)
    for dy in range(0, trunk_h + 1):
        t = dy / max(1, trunk_h)
        ox = int(round(math.sin(t * 2.2) * 0.8))
        oz = int(round(math.cos(t * 1.8) * 0.6 - 0.5))
        y = gy + dy
        world.set(tx + ox, y, tz + oz, _wood_block(tx + ox, y, tz + oz), ZONE)
        if dy <= trunk_h // 2:
            world.set(tx + ox + 1, y, tz + oz, _wood_block(tx + ox + 1, y, tz + oz), ZONE)
            if dy <= 2:
                world.set(tx + ox, y, tz + oz + 1, _wood_block(tx + ox, y, tz + oz + 1), ZONE)

    # Spreading 6-connected boughs + layered icy canopy pads
    crown_y = gy + trunk_h
    for bdx, bdy, bdz, pad_r in branches:
        start = (tx, gy + max(3, trunk_h - 3), tz)
        mid = (tx + bdx // 2, gy + trunk_h - 1 + bdy // 2, tz + bdz // 2)
        end = (tx + bdx, crown_y + bdy, tz + bdz)
        world.draw_6conn_limb([start, mid, end], block="oak_wood", zone=ZONE, overwrite=True)
        _canopy_pad(world, end[0], end[1] + 1, end[2], pad_r, 1.8, pad_r)

    # Broad upper crown cap tying the tiered canopy together
    _canopy_pad(world, tx, crown_y + 3, tz, canopy_r, 2.0, canopy_r * 0.92)
    _canopy_pad(world, tx, crown_y + 5, tz, canopy_r * 0.65, 1.4, canopy_r * 0.62)


def build(world: VoxelWorld) -> None:
    # 1) Front-Left Dramatic Outward-Leaning Ice Spike Cluster (matches far-left of reference image)
    left_spikes = [
        (-26.0, 5.0, 22, 2.8, -5.0, 1.5, 1.0),   # Tallest hero outer spike leaning outward-west
        (-23.0, 2.0, 17, 2.3, -3.0, -0.5, 2.0),  # Secondary tall inner-back spike
        (-25.0, 9.0, 14, 2.0, -3.5, 2.5, 3.0),   # Front-leaning companion spike
        (-21.0, 6.0, 11, 1.7, -1.8, 1.2, 4.0),   # Lower inner crystal spike
    ]
    for bx, bz, h, br, lx, lz, seed in left_spikes:
        by = _ground_y(world, int(round(bx)), int(round(bz)))
        _build_ice_spike(world, bx, by, bz, h, br, lx, lz, seed)

    # 2) Mid-Back Slender Ice Spikes framing the right (East) side of the Ice Castle
    back_spikes = [
        (-4.0, -16.0, 11, 1.6, 0.5, -0.5, 5.0),
        (1.0, -13.0, 15, 2.0, 1.8, -1.0, 6.0),
    ]
    for bx, bz, h, br, lx, lz, seed in back_spikes:
        by = _ground_y(world, int(round(bx)), int(round(bz)))
        _build_ice_spike(world, bx, by, bz, h, br, lx, lz, seed)

    # 3) Small Ice Crystal Clusters (front-center peninsula + front-left + east front lip)
    _crystal_cluster(world, -4, 22, scale=1)
    _crystal_cluster(world, 3, 21, scale=1)
    _crystal_cluster(world, -18, 13, scale=0)
    _crystal_cluster(world, 16, 13, scale=1)

    # 4) Two Stylized Frost Trees on the East Lobe (tall back-right + medium front-right)
    _build_frost_tree(
        world,
        tx=16,
        tz=-6,
        trunk_h=10,
        canopy_r=6.8,
        branches=[
            (-5, 0, -2, 4.4),
            (5, 0, -3, 4.2),
            (-4, -1, 4, 4.0),
            (5, 0, 3, 4.3),
            (0, 1, -5, 3.8),
        ],
    )
    _build_frost_tree(
        world,
        tx=23,
        tz=5,
        trunk_h=8,
        canopy_r=5.4,
        branches=[
            (-4, 0, -2, 3.6),
            (4, 0, -2, 3.5),
            (-3, -1, 3, 3.4),
            (4, 0, 3, 3.6),
        ],
    )
