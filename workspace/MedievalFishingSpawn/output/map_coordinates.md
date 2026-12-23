# Aethelgard Spire — Floating Medieval Fishing RNG Spawn Coordinates Guide

Paste `medieval_fishing_spawn.schem` using WorldEdit or FAWE (`//schem load medieval_fishing_spawn` -> `//paste`), or load `medieval_fishing_spawn.litematic` in Litematica.
Both `Offset` and `WEOffset` are aligned directly to **`/setworldspawn 0 53 0`** (standing on block `(0, 52, 0)`), facing North (`-Z`) toward the Lantern Fountain Monument and towering Hilltop Citadel Keep.

- **Dimensions**: `138 × 116 × 144` blocks
- **Total Non-Air Blocks**: `258,136` (`160` unique blockstates)
- **Harbor Water Level**: `Y = 44`
- **Minecraft DataVersion**: `3955` (MC 1.21.1+, seamlessly upgraded by 1.21.4–26.3 DataFixerUpper)

## Core Landmarks & NPC / Plugin Setup

| Area / Landmark | Minecraft Coordinates `(X, Y, Z)` | Notes |
| :--- | :--- | :--- |
| **World Spawn** | `(0, 53, 0)` | Compass-rose plaza (floor block `Y = 52`) |
| **Lantern Fountain Monument** | `(0, 52, -8)` | Central glowing medieval landmark |
| **Leaderboards Hall — #1 Gold** | `(0, 56, 18)` | Podium top facing North (`-Z`) |
| **Leaderboards Hall — #2 Iron** | `(-4, 55, 17)` | Podium top facing North (`-Z`) |
| **Leaderboards Hall — #3 Copper** | `(4, 55, 17)` | Podium top facing North (`-Z`) |
| **Leaderboard Wall — Richest** | `(-7, 57, 22)` | Hologram/sign wall |
| **Leaderboard Wall — Top Catches** | `(0, 58, 23)` | Center main hologram/sign wall |
| **Leaderboard Wall — Dungeons** | `(7, 57, 22)` | Hologram/sign wall |
| **Info & Rules Lectern** | `(-5, 53, 3)` | Just off spawn center |
| **Blacksmith Anvil Courtyard** | `(-29, 52, -5)` | Facing East bridge; 2 anvils, smithing table, grindstone, cauldron |
| **Blacksmith Lava Forge Hearth** | `(-42, 52, -5)` | Recessed lava hearth + smoking chimney |
| **Blacksmith Waterwheel** | `(-22, 50, 6)` | Turning timber wheel in millstream |
| **Enchanter Cottage — Table** | `(-34, 55, 24)` | Full 15+ bookshelf ring, lectern, brewing stand |
| **Enchanter Wizard Turret & Relic** | `(-43, 86, 29)` | Floating amethyst crystal relic crowning turret |
| **Crates Vault Rotunda Center** | `(38, 53, 6)` | Open colonnade rotunda East of Spawn |
| **Hilltop Citadel Keep Entrance** | `(8, 70, -41)` | Grand arched keep hall atop north cliff |
| **Citadel Central Spire Peak** | `(8, 112, -48)` | Tallest point of the floating island |
| **Coastal Striped Lighthouse** | `(37, 47, 43)` | Beacon gallery rises to `Y = 74`, cap `Y = 80` |
| **Moored Medieval Fishing Cog** | `(18, 45, 45)` | Floating in East Harbor Lagoon |
| **Fishmonger / Sell Stalls** | `(-15, 47, 30)`, `(-9, 47, 30)`, `(-3, 47, 30)` | 3 waterfront sell NPC stalls |
| **Dungeon Bastion Gatehouse** | `(28, 53, -20)` | Ruined twin-tower entrance to cavern stair |
| **Dungeon Party Staging Platform** | `(48, 46, -32)` | Flat platform for `MopoDungeons` NPCs/queues |
| **Dungeon Rune Portal Arch** | `(53, 46, -32)` | Monumental glowing portal facing West (`-X`) |

## `MopoRngFishing` Fishing Spots (4 Distinct Areas)

| Fishing Spot | Player Standing `(X, Y, Z)` | Water Surface `Y` | Vibe |
| :--- | :--- | :--- | :--- |
| **Main T-Head Harbor Pier** | `(0, 47, 50)` | `44` | Spacious open lagoon casting deck w/ crane |
| **Lighthouse Angler Jetty** | `(27, 47, 43)` | `44` | Coastal jetty by moored cog & lighthouse |
| **Secret Waterfall Grotto** | `(-18, 48, -23)` | `46` | Hidden cave behind curtain waterfall + amethyst |
| **Upper Alpine Spring Pond** | `(-13, 59, -35)` | `58` | Scenic mountain spring beneath castle waterfall |

## `MopoCrates` Pedestal Locations (6 Rarity Crates)

| Rarity | Crate Anchor `(X, Y, Z)` | Hologram Height (`Y + 2.55`) | Accent Block |
| :--- | :--- | :--- | :--- |
| **Common** | `(41, 53, 0)` | `55.55` | `iron_block` |
| **Uncommon** | `(44, 53, 2)` | `55.55` | `emerald_block` |
| **Rare** | `(45, 53, 5)` | `55.55` | `diamond_block` |
| **Epic** | `(45, 53, 7)` | `55.55` | `amethyst_block` |
| **Legendary** | `(44, 53, 10)` | `55.55` | `gold_block` |
| **Mythic** | `(41, 53, 12)` | `55.55` | `crying_obsidian` |
