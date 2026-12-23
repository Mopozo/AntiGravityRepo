# Dark Oak Woodland Grove Skygen Island — Coordinate Map

- **Theme**: Open PvP-ready Dark Oak Woodland Clearing — spacious flat glade, staggered non-symmetrical gen pedestals, rim-hugging high-canopy gnarled dark oak trees, and compact perimeter boulders/moss/mushrooms — zero enclosing shrub walls or berry bushes
- **Scale**: `1 Blender unit = 1 Minecraft block`
- **Coordinates**: MC `(+X East, +Y Up, +Z South)` <-> Blender `(+X East, +Y North, +Z Up)`
- **Base Circle**: Diameter `20` blocks (`R = 10.0`), center `(-0.5, -0.5)`
- **Flat Underside**: Strictly `y = 0` (matching `sculk_skygen_island`)
- **Full Bounds**: `x in [-10..9]`, `y in [0..13]`, `z in [-10..9]`
- **Dimensions (WxHxD)**: `20 x 14 x 20`
- **Total Blocks**: `1091` | **Unique Blockstates**: `58`

## Gen Spots (Staggered, asymmetric low step-up pedestals with open sky & wide PvP rings)

| Spot | 1x1 Gen Block (MC) | 3x3 Pedestal Footprint (X, Z) | Socket Block (`y=1`) | Placeholder Block (`y=2`) |
| :--- | :--- | :--- | :--- | :--- |
| **SW Glade Gen (`Gen_1`)** | `(-5, 2, 4)` | `x in [-6..-4], z in [3..5]` | `minecraft:chiseled_stone_bricks` | `minecraft:emerald_ore` |
| **NE Clearing Gen (`Gen_2`)** | `(4, 2, -2)` | `x in [3..5], z in [-3..-1]` | `minecraft:chiseled_stone_bricks` | `minecraft:emerald_ore` |

- **South Arrival Spawn**: Wide-open South meadow entry (`x in [-3..2], z in [7..9]`, spawn `(0, 2, 8)` or `(-1, 2, 8)`) facing North (`-Z`) directly into the open PvP glade.
- **Rim-Hugging Trees**: Hero Ancient Dark Oak at `(-3.5, -7.5)` (NNW outer rim), East Leaning Dark Oak at `(6.5, -5.5)` (ENE outer rim) — both with high vaulted canopies (`y >= 6..7` underneath) for unobstructed PvP headroom.

## Section Block Counts

| Zone / Collection | Blocks |
| :--- | ---: |
| `01_Terrain_Woodland` | 599 |
| `02_Gen_Pedestals` | 36 |
| `03_Dark_Oak_Trees` | 331 |
| `04_Shrubs_And_Undergrowth` | 98 |
| `05_Boulders_Log_And_Flora` | 27 |
