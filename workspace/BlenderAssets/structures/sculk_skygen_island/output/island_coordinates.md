# Sculk Skygen Island — Coordinate Map

- **Theme**: Ancient City Ruin & Sculk Overgrowth (top-only flat-bottom crust)
- **Scale**: `1 Blender unit = 1 Minecraft block`
- **Coordinates**: MC `(+X East, +Y Up, +Z South)` ↔ Blender `(+X East, +Y North, +Z Up)`
- **Base Circle**: Diameter `20` blocks (`R = 10.0`), center `(-0.5, -0.5)` → `x ∈ [-10..9]`, `z ∈ [-10..9]`
- **Flat Underside**: Strictly `y = 0` (zero blocks below `y = 0`)
- **Full Bounds (incl. buttresses & arches)**: `x ∈ [-11..10]`, `y ∈ [0..12]`, `z ∈ [-11..9]`
- **Dimensions (W×H×D)**: `22 × 13 × 21`
- **Total Blocks**: `1106` | **Unique Blockstates**: `59`

## Gen Spots (Symmetric 3×3 Framed Pedestals)

| Spot | 1×1 Gen Block (MC) | 3×3 Pedestal Footprint (X, Z) | Socket Block (`y=1`) | Placeholder Block (`y=2`) |
| :--- | :--- | :--- | :--- | :--- |
| **West Gen (`Gen_1`)** | `(-5, 2, 1)` | `x ∈ [-6..-4], z ∈ [0..2]` | `minecraft:reinforced_deepslate` | `minecraft:deepslate_diamond_ore` |
| **East Gen (`Gen_2`)** | `(4, 2, 1)` | `x ∈ [3..5], z ∈ [0..2]` | `minecraft:reinforced_deepslate` | `minecraft:deepslate_diamond_ore` |

- **South Arrival Spawn**: `(0, 2, 8)` or `(-1, 2, 8)` facing North (`-Z`) toward the glowing conduit, both gen pedestals, and the broken Ancient City portal arch.
- **Central Promenade**: 6 blocks wide (`x ∈ [-3..2]`) between the two 3×3 pedestals.

## Section Block Counts

| Zone / Collection | Blocks |
| :--- | ---: |
| `01_Terrain_Crust` | 724 |
| `02_Gen_Pedestals` | 36 |
| `03_Ancient_City_Arch` | 164 |
| `04_Ruined_Pillars_And_Ribs` | 95 |
| `05_Sculk_Overgrowth_And_Props` | 87 |
