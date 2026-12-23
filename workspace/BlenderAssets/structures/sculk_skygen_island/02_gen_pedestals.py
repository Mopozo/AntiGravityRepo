"""Section 02: Two symmetric 3x3 framed gen pedestals with 1x1 center gen spots."""
from __future__ import annotations

from voxel_core import GEN_EAST_CENTER, GEN_WEST_CENTER, VoxelWorld

ZONE = "02_Gen_Pedestals"


def _build_single_pedestal(world: VoxelWorld, cx: int, cy: int, cz: int) -> None:
    """Builds a 3x3 Ancient City framed gen pedestal centered at (cx, cy, cz).

    y = cy - 1 (=1): reinforced_deepslate socket under center, chiseled corners, polished edges.
    y = cy     (=2): inward-facing polished_deepslate_stairs on cardinal edges,
                     deepslate_tile_slab[type=bottom] on corners,
                     deepslate_diamond_ore 1x1 gen placeholder at center.
    Clearance: walking ring around 3x3 (y=2..5) and headroom above 3x3 (y=3..7) are guaranteed air.
    """
    # Guarantee clean walking ring and open sky above each pedestal
    for y in range(cy, cy + 4):
        for dz in range(-2, 3):
            for dx in range(-2, 3):
                world.clear(cx + dx, y, cz + dz)
    for y in range(cy + 4, cy + 6):
        for dz in range(-1, 2):
            for dx in range(-1, 2):
                world.clear(cx + dx, y, cz + dz)

    # Embedded base at y = cy - 1 (y = 1)
    for dz in (-1, 0, 1):
        for dx in (-1, 0, 1):
            x, z = cx + dx, cz + dz
            if dx == 0 and dz == 0:
                world.set(x, cy - 1, z, "reinforced_deepslate", ZONE)
            elif abs(dx) == 1 and abs(dz) == 1:
                world.set(x, cy - 1, z, "chiseled_deepslate", ZONE)
            else:
                world.set(x, cy - 1, z, "polished_deepslate", ZONE)

    # Raised 3x3 frame at y = cy (y = 2)
    world.slab(cx - 1, cy, cz - 1, "deepslate_tile", "bottom", ZONE)
    world.slab(cx + 1, cy, cz - 1, "deepslate_tile", "bottom", ZONE)
    world.slab(cx - 1, cy, cz + 1, "deepslate_tile", "bottom", ZONE)
    world.slab(cx + 1, cy, cz + 1, "deepslate_tile", "bottom", ZONE)

    # Cardinal edge stairs facing inward toward the 1x1 center gen block
    world.stair(cx, cy, cz - 1, "polished_deepslate", "south", "bottom", ZONE)
    world.stair(cx, cy, cz + 1, "polished_deepslate", "north", "bottom", ZONE)
    world.stair(cx - 1, cy, cz, "polished_deepslate", "east", "bottom", ZONE)
    world.stair(cx + 1, cy, cz, "polished_deepslate", "west", "bottom", ZONE)

    # Center 1x1 gen placeholder block (bright ore readable against dark slate)
    world.set(cx, cy, cz, "deepslate_diamond_ore", ZONE)


def build(world: VoxelWorld) -> None:
    _build_single_pedestal(world, *GEN_WEST_CENTER)
    _build_single_pedestal(world, *GEN_EAST_CENTER)
