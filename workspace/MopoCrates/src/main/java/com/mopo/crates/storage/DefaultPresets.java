package com.mopo.crates.storage;

import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateAnimationDef.AnimationKeyframe;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateEffectDef.EffectLayer;
import com.mopo.crates.model.CrateEffectDef.EffectSound;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.CrateModelDef.ModelPart;
import com.mopo.crates.model.CrateReward;
import com.mopo.crates.model.KeyMode;

import java.util.ArrayList;
import java.util.List;

public final class DefaultPresets {
    private DefaultPresets() {
    }

    private static ModelPart b(String id, String name, String mat,
                               double x, double y, double z,
                               double sx, double sy, double sz) {
        return ModelPart.block(id, name, mat, x, y, z, sx, sy, sz);
    }

    private static ModelPart it(String id, String name, String mat,
                                double x, double y, double z,
                                double sx, double sy, double sz) {
        return ModelPart.item(id, name, mat, x, y, z, sx, sy, sz);
    }

    private static CrateReward reward(String id, String name, String mat, int amt, double weight, String color, boolean broadcast) {
        CrateReward r = new CrateReward(id, name, mat, amt, weight, color);
        r.broadcast = broadcast;
        return r;
    }

    private static CrateDefinition makeCrate(String id, String displayName, String desc,
                                             String keyMat, String keyName, String keyLoreColor,
                                             String titleColor, String modelId,
                                             String idleEff, String openEff, String winEff, String animId,
                                             List<CrateReward> rewards) {
        CrateDefinition c = new CrateDefinition(id, displayName);
        c.description = desc;
        c.keyMode = KeyMode.BOTH;
        c.keyMaterial = keyMat;
        c.keyDisplayName = keyName;
        c.keyLore = new ArrayList<>(List.of(
                "<gray>Use at a " + keyLoreColor + displayName.replaceAll("<[^>]+>", ""),
                "<dark_gray>Supports Physical & Virtual keys"
        ));
        c.hologramLines = new ArrayList<>(List.of(
                titleColor + "<bold>" + displayName.replaceAll("<[^>]+>", "").toUpperCase(),
                "<gray>Right-Click to Open",
                "<yellow>Left-Click to Preview"
        ));
        c.modelId = modelId;
        c.idleEffectId = idleEff;
        c.openEffectId = openEff;
        c.winEffectId = winEff;
        c.animationId = animId;
        c.rewards.addAll(rewards);
        return c;
    }

    public static List<CrateModelDef> defaultModels() {
        List<CrateModelDef> list = new ArrayList<>();

        // 1. Royal Gilded Chest
        CrateModelDef royal = new CrateModelDef("royal_chest", "Royal Gilded Chest", "Stepped marble dais, gilded royal chest, arched lid, and floating crown star");
        royal.parts.add(b("base_plinth", "Blackstone Plinth", "POLISHED_BLACKSTONE_BRICKS", 0, 0.0, 0, 1.32, 0.14, 1.32));
        royal.parts.add(b("base_marble", "Marble Dais", "QUARTZ_BLOCK", 0, 0.14, 0, 1.14, 0.14, 1.14));
        royal.parts.add(b("base_trim", "Gilded Rim", "GOLD_BLOCK", 0, 0.25, 0, 1.18, 0.04, 1.18));
        royal.parts.add(b("body_chest", "Chest Body", "DARK_OAK_PLANKS", 0, 0.28, 0, 0.90, 0.56, 0.78));
        royal.parts.add(b("pillar_fl", "Gold Strap FL", "GOLD_BLOCK", -0.43, 0.28, 0.37, 0.10, 0.58, 0.10));
        royal.parts.add(b("pillar_fr", "Gold Strap FR", "GOLD_BLOCK", 0.43, 0.28, 0.37, 0.10, 0.58, 0.10));
        royal.parts.add(b("pillar_bl", "Gold Strap BL", "GOLD_BLOCK", -0.43, 0.28, -0.37, 0.10, 0.58, 0.10));
        royal.parts.add(b("pillar_br", "Gold Strap BR", "GOLD_BLOCK", 0.43, 0.28, -0.37, 0.10, 0.58, 0.10));
        royal.parts.add(b("trim_lock_f", "Lock Plate F", "IRON_BLOCK", 0, 0.56, 0.41, 0.22, 0.22, 0.07));
        royal.parts.add(b("trim_lock_b", "Lock Plate B", "IRON_BLOCK", 0, 0.56, -0.41, 0.22, 0.22, 0.07));
        royal.parts.add(b("trim_band", "Royal Band", "GOLD_BLOCK", 0, 0.78, 0, 0.96, 0.08, 0.84).glow("#FFD166"));
        royal.parts.add(b("lid_lower", "Purpur Lid", "PURPUR_BLOCK", 0, 0.86, 0, 0.94, 0.18, 0.82));
        royal.parts.add(b("lid_arch", "Arched Crest", "PURPUR_BLOCK", 0, 1.04, 0, 0.72, 0.14, 0.62));
        royal.parts.add(b("lid_finial", "Gold Crest", "GOLD_BLOCK", 0, 1.16, 0, 0.32, 0.10, 0.32).glow("#FFE066"));
        royal.parts.add(it("gem_crown", "Crown Star", "NETHER_STAR", 0, 1.56, 0, 0.52, 0.52, 0.52).glow("#FFE066").billboard("CENTER"));
        royal.parts.add(it("gem_l", "Royal Shard L", "AMETHYST_SHARD", -0.52, 1.32, 0, 0.28, 0.28, 0.28).glow("#C084FC").rot(0, 0, 22));
        royal.parts.add(it("gem_r", "Royal Shard R", "AMETHYST_SHARD", 0.52, 1.32, 0, 0.28, 0.28, 0.28).glow("#C084FC").rot(0, 0, -22));
        list.add(royal);

        // 2. Arcane Crystal Pedestal
        CrateModelDef crystal = new CrateModelDef("crystal_pedestal", "Arcane Crystal Pedestal", "Octagonal basalt dais with tilted amethyst crystal spires and arcane shards");
        crystal.parts.add(b("base_oct1", "Basalt Oct A", "POLISHED_BLACKSTONE", 0, 0.0, 0, 1.18, 0.16, 1.18));
        crystal.parts.add(b("base_oct2", "Basalt Oct B", "POLISHED_BLACKSTONE", 0, 0.0, 0, 1.18, 0.16, 1.18).rot(0, 45, 0));
        crystal.parts.add(b("base_rune", "Rune Plinth", "CRYING_OBSIDIAN", 0, 0.16, 0, 0.88, 0.20, 0.88));
        crystal.parts.add(b("body_pillar", "Amethyst Pillar", "AMETHYST_BLOCK", 0, 0.36, 0, 0.56, 0.62, 0.56).glow("#C084FC"));
        crystal.parts.add(b("trim_collar", "Void Collar", "OBSIDIAN", 0, 0.96, 0, 0.68, 0.08, 0.68).rot(0, 45, 0));
        crystal.parts.add(b("pillar_s1", "Spire NW", "AMETHYST_BLOCK", -0.44, 0.28, -0.44, 0.22, 0.68, 0.22).rot(-18, 0, 18));
        crystal.parts.add(b("pillar_s2", "Spire NE", "AMETHYST_BLOCK", 0.44, 0.28, -0.44, 0.22, 0.68, 0.22).rot(-18, 0, -18));
        crystal.parts.add(b("pillar_s3", "Spire SW", "PURPLE_STAINED_GLASS", -0.44, 0.28, 0.44, 0.20, 0.58, 0.20).rot(18, 0, 18));
        crystal.parts.add(b("pillar_s4", "Spire SE", "PURPLE_STAINED_GLASS", 0.44, 0.28, 0.44, 0.20, 0.58, 0.20).rot(18, 0, -18));
        crystal.parts.add(b("lid_crystal", "Floating Prism", "AMETHYST_BLOCK", 0, 1.08, 0, 0.38, 0.38, 0.38).rot(35, 45, 0).glow("#E879F9"));
        crystal.parts.add(b("lid_halo", "Glass Crown", "MAGENTA_STAINED_GLASS", 0, 1.18, 0, 0.52, 0.08, 0.52).rot(0, 45, 0));
        crystal.parts.add(it("gem_core", "Arcane Crystal", "AMETHYST_SHARD", 0, 1.62, 0, 0.58, 0.58, 0.58).glow("#E879F9").billboard("CENTER"));
        crystal.parts.add(it("gem_l", "Echo Prism L", "ECHO_SHARD", -0.60, 1.18, 0, 0.34, 0.34, 0.34).glow("#38BDF8").rot(15, 0, 28));
        crystal.parts.add(it("gem_r", "Echo Prism R", "ECHO_SHARD", 0.60, 1.18, 0, 0.34, 0.34, 0.34).glow("#38BDF8").rot(-15, 0, -28));
        list.add(crystal);

        // 3. Quantum Tech Core
        CrateModelDef tech = new CrateModelDef("tech_core", "Quantum Tech Core", "Deepslate reactor pad, copper containment struts, glass chamber, and plasma core");
        tech.parts.add(b("base_pad", "Deepslate Pad", "DEEPSLATE_TILES", 0, 0.0, 0, 1.24, 0.14, 1.24));
        tech.parts.add(b("base_trim", "Copper Pad", "WAXED_COPPER_BLOCK", 0, 0.0, 0, 1.02, 0.18, 1.02).rot(0, 45, 0));
        tech.parts.add(b("body_chamber", "Glass Chamber", "LIGHT_BLUE_STAINED_GLASS", 0, 0.18, 0, 0.78, 0.76, 0.78));
        tech.parts.add(b("core_plasma", "Plasma Core", "SEA_LANTERN", 0, 0.30, 0, 0.50, 0.50, 0.50).glow("#38BDF8"));
        tech.parts.add(b("pillar_1", "Strut NW", "IRON_BLOCK", -0.44, 0.14, -0.44, 0.16, 0.88, 0.16));
        tech.parts.add(b("pillar_2", "Strut NE", "IRON_BLOCK", 0.44, 0.14, -0.44, 0.16, 0.88, 0.16));
        tech.parts.add(b("pillar_3", "Strut SW", "IRON_BLOCK", -0.44, 0.14, 0.44, 0.16, 0.88, 0.16));
        tech.parts.add(b("pillar_4", "Strut SE", "IRON_BLOCK", 0.44, 0.14, 0.44, 0.16, 0.88, 0.16));
        tech.parts.add(b("trim_ring1", "Reactor Ring A", "IRON_BLOCK", 0, 0.52, 0, 0.96, 0.08, 0.96).rot(0, 45, 0));
        tech.parts.add(b("trim_ring2", "Copper Ring", "WAXED_COPPER_BLOCK", 0, 0.52, 0, 0.92, 0.10, 0.92));
        tech.parts.add(b("lid_cap", "Emitter Cap", "IRON_BLOCK", 0, 1.00, 0, 1.06, 0.12, 1.06));
        tech.parts.add(b("lid_dish", "Emitter Dish", "DEEPSLATE_TILES", 0, 1.12, 0, 0.72, 0.10, 0.72).rot(0, 45, 0));
        tech.parts.add(b("lid_coil", "Power Coil", "SEA_LANTERN", 0, 1.22, 0, 0.28, 0.16, 0.28).glow("#00E5FF"));
        tech.parts.add(it("gem_node", "Quantum Orb", "HEART_OF_THE_SEA", 0, 1.62, 0, 0.48, 0.48, 0.48).glow("#00E5FF").billboard("CENTER"));
        list.add(tech);

        // 4. Ancient Relic Altar
        CrateModelDef altar = new CrateModelDef("ancient_altar", "Ancient Relic Altar", "Mossy temple steps, carved obelisks, dark prismarine table, and hovering beacon");
        altar.parts.add(b("base_step1", "Temple Base", "MOSSY_STONE_BRICKS", 0, 0.0, 0, 1.40, 0.14, 1.40));
        altar.parts.add(b("base_step2", "Stone Step", "STONE_BRICKS", 0, 0.14, 0, 1.14, 0.14, 1.14));
        altar.parts.add(b("body_table", "Altar Table", "DARK_PRISMARINE", 0, 0.28, 0, 0.80, 0.50, 0.80));
        altar.parts.add(b("trim_ledge", "Carved Ledge", "CHISELED_STONE_BRICKS", 0, 0.76, 0, 0.96, 0.10, 0.96));
        altar.parts.add(b("pillar_1", "Obelisk NW", "CHISELED_STONE_BRICKS", -0.52, 0.14, -0.52, 0.20, 0.82, 0.20));
        altar.parts.add(b("pillar_2", "Obelisk NE", "CHISELED_STONE_BRICKS", 0.52, 0.14, -0.52, 0.20, 0.82, 0.20));
        altar.parts.add(b("pillar_3", "Obelisk SW", "CHISELED_STONE_BRICKS", -0.52, 0.14, 0.52, 0.20, 0.82, 0.20));
        altar.parts.add(b("pillar_4", "Obelisk SE", "CHISELED_STONE_BRICKS", 0.52, 0.14, 0.52, 0.20, 0.82, 0.20));
        altar.parts.add(b("pillar_m1", "Moss Cap NW", "MOSS_BLOCK", -0.52, 0.96, -0.52, 0.22, 0.08, 0.22));
        altar.parts.add(b("pillar_m2", "Moss Cap NE", "MOSS_BLOCK", 0.52, 0.96, -0.52, 0.22, 0.08, 0.22));
        altar.parts.add(b("pillar_m3", "Moss Cap SW", "MOSS_BLOCK", -0.52, 0.96, 0.52, 0.22, 0.08, 0.22));
        altar.parts.add(b("pillar_m4", "Moss Cap SE", "MOSS_BLOCK", 0.52, 0.96, 0.52, 0.22, 0.08, 0.22));
        altar.parts.add(b("lid_beacon", "Relic Beacon", "BEACON", 0, 0.86, 0, 0.52, 0.52, 0.52).glow("#5EEAD4"));
        altar.parts.add(it("gem_relic", "Ancient Relic", "TOTEM_OF_UNDYING", 0, 1.66, 0, 0.50, 0.50, 0.50).glow("#FACC15").billboard("CENTER"));
        list.add(altar);

        // 5. Infernal Nether Forge
        CrateModelDef infernal = new CrateModelDef("infernal_forge", "Infernal Nether Forge", "Volcanic blackstone base, magma furnace core, netherite horns, and ember lid");
        infernal.parts.add(b("base_ash", "Blackstone Base", "POLISHED_BLACKSTONE", 0, 0.0, 0, 1.30, 0.16, 1.30));
        infernal.parts.add(b("base_gild", "Gilded Rim", "GILDED_BLACKSTONE", 0, 0.16, 0, 1.12, 0.12, 1.12));
        infernal.parts.add(b("body_pit", "Magma Pit", "MAGMA_BLOCK", 0, 0.28, 0, 0.86, 0.14, 0.86).glow("#FF6B2B"));
        infernal.parts.add(b("body_wall", "Furnace Wall", "RED_NETHER_BRICKS", 0, 0.40, 0, 0.88, 0.46, 0.88));
        infernal.parts.add(b("core_ember", "Ember Heart", "SHROOMLIGHT", 0, 0.50, 0, 0.56, 0.36, 0.56).glow("#FF8C00"));
        infernal.parts.add(b("trim_nether", "Netherite Trim", "NETHERITE_BLOCK", 0, 0.78, 0, 0.98, 0.10, 0.98));
        infernal.parts.add(b("pillar_h1", "Horn NW", "BASALT", -0.48, 0.28, -0.48, 0.18, 0.88, 0.18).rot(-16, 0, 16));
        infernal.parts.add(b("pillar_h2", "Horn NE", "BASALT", 0.48, 0.28, -0.48, 0.18, 0.88, 0.18).rot(-16, 0, -16));
        infernal.parts.add(b("pillar_h3", "Horn SW", "BASALT", -0.48, 0.28, 0.48, 0.18, 0.88, 0.18).rot(16, 0, 16));
        infernal.parts.add(b("pillar_h4", "Horn SE", "BASALT", 0.48, 0.28, 0.48, 0.18, 0.88, 0.18).rot(16, 0, -16));
        infernal.parts.add(b("lid_forge", "Anvil Lid", "BLACKSTONE", 0, 0.88, 0, 0.92, 0.18, 0.92));
        infernal.parts.add(b("lid_crown", "Gold Crown", "GOLD_BLOCK", 0, 1.06, 0, 0.52, 0.12, 0.52).rot(0, 45, 0).glow("#FF5500"));
        infernal.parts.add(it("gem_ember", "Soul Ember", "FIRE_CHARGE", 0, 1.56, 0, 0.48, 0.48, 0.48).glow("#FF6B2B").billboard("CENTER"));
        infernal.parts.add(it("gem_rod", "Blaze Core", "BLAZE_ROD", 0.50, 1.28, 0, 0.34, 0.34, 0.34).glow("#FFD166").rot(0, 0, -25));
        list.add(infernal);

        // 6. Glacial Frost Vault
        CrateModelDef glacial = new CrateModelDef("glacial_vault", "Glacial Frost Vault", "Glacier snow dais, blue ice vault, angled icicle spires, and frost heart");
        glacial.parts.add(b("base_snow", "Snow Dais", "SNOW_BLOCK", 0, 0.0, 0, 1.32, 0.15, 1.32));
        glacial.parts.add(b("base_ice", "Glacier Base", "PACKED_ICE", 0, 0.15, 0, 1.12, 0.15, 1.12).rot(0, 45, 0));
        glacial.parts.add(b("body_vault", "Blue Ice Vault", "BLUE_ICE", 0, 0.30, 0, 0.84, 0.58, 0.84));
        glacial.parts.add(b("trim_prism", "Frost Trim", "PRISMARINE_BRICKS", 0, 0.56, 0, 0.92, 0.10, 0.92));
        glacial.parts.add(b("pillar_i1", "Icicle NW", "PACKED_ICE", -0.48, 0.24, -0.48, 0.18, 0.84, 0.18).rot(-12, 0, 12));
        glacial.parts.add(b("pillar_i2", "Icicle NE", "PACKED_ICE", 0.48, 0.24, -0.48, 0.18, 0.84, 0.18).rot(-12, 0, -12));
        glacial.parts.add(b("pillar_i3", "Icicle SW", "PACKED_ICE", -0.48, 0.24, 0.48, 0.18, 0.84, 0.18).rot(12, 0, 12));
        glacial.parts.add(b("pillar_i4", "Icicle SE", "PACKED_ICE", 0.48, 0.24, 0.48, 0.18, 0.84, 0.18).rot(12, 0, -12));
        glacial.parts.add(b("lid_glass", "Frosted Lid", "LIGHT_BLUE_STAINED_GLASS", 0, 0.88, 0, 0.88, 0.20, 0.88).glow("#7DD3FC"));
        glacial.parts.add(b("lid_spire", "Ice Spire", "BLUE_ICE", 0, 1.08, 0, 0.44, 0.20, 0.44).rot(0, 45, 0));
        glacial.parts.add(it("gem_frost", "Frost Heart", "DIAMOND", 0, 1.60, 0, 0.54, 0.54, 0.54).glow("#7DD3FC").billboard("CENTER"));
        glacial.parts.add(it("gem_l", "Frost Shard L", "PRISMARINE_SHARD", -0.56, 1.24, 0, 0.32, 0.32, 0.32).rot(0, 0, 30));
        glacial.parts.add(it("gem_r", "Frost Shard R", "PRISMARINE_SHARD", 0.56, 1.24, 0, 0.32, 0.32, 0.32).rot(0, 0, -30));
        list.add(glacial);

        // 7. Ender Void Obelisk
        CrateModelDef obelisk = new CrateModelDef("void_obelisk", "Ender Void Obelisk", "Obsidian plinth, tapered crying obsidian shaft, orbiting rune monoliths, and Ender Eye");
        obelisk.parts.add(b("base_obs", "Obsidian Plinth", "OBSIDIAN", 0, 0.0, 0, 1.26, 0.18, 1.26));
        obelisk.parts.add(b("base_purp", "Purpur Step", "PURPUR_PILLAR", 0, 0.18, 0, 0.96, 0.14, 0.96).rot(0, 45, 0));
        obelisk.parts.add(b("body_lower", "Obelisk Base", "CRYING_OBSIDIAN", 0, 0.32, 0, 0.68, 0.46, 0.68));
        obelisk.parts.add(b("body_upper", "Obelisk Shaft", "OBSIDIAN", 0, 0.78, 0, 0.48, 0.44, 0.48));
        obelisk.parts.add(b("trim_band1", "End Collar Low", "END_STONE_BRICKS", 0, 0.74, 0, 0.74, 0.08, 0.74));
        obelisk.parts.add(b("trim_band2", "End Collar Hi", "END_STONE_BRICKS", 0, 1.18, 0, 0.56, 0.08, 0.56));
        obelisk.parts.add(b("trim_rune_1", "Rune Monolith N", "OBSIDIAN", 0, 0.66, -0.68, 0.16, 0.44, 0.16).rot(0, 45, 0).glow("#A855F7"));
        obelisk.parts.add(b("trim_rune_2", "Rune Monolith S", "OBSIDIAN", 0, 0.66, 0.68, 0.16, 0.44, 0.16).rot(0, 45, 0).glow("#A855F7"));
        obelisk.parts.add(b("trim_rune_3", "Rune Monolith W", "OBSIDIAN", -0.68, 0.66, 0, 0.16, 0.44, 0.16).rot(0, 45, 0).glow("#A855F7"));
        obelisk.parts.add(b("trim_rune_4", "Rune Monolith E", "OBSIDIAN", 0.68, 0.66, 0, 0.16, 0.44, 0.16).rot(0, 45, 0).glow("#A855F7"));
        obelisk.parts.add(b("lid_cap", "Void Capstone", "PURPUR_BLOCK", 0, 1.26, 0, 0.42, 0.18, 0.42).rot(0, 45, 0));
        obelisk.parts.add(b("lid_glass", "Void Lens", "MAGENTA_STAINED_GLASS", 0, 1.44, 0, 0.34, 0.16, 0.34).glow("#D946EF"));
        obelisk.parts.add(it("gem_eye", "Ender Eye", "ENDER_EYE", 0, 1.82, 0, 0.50, 0.50, 0.50).glow("#C084FC").billboard("CENTER"));
        list.add(obelisk);

        // 8. Overgrown Nature Shrine
        CrateModelDef nature = new CrateModelDef("nature_shrine", "Overgrown Nature Shrine", "Terraced moss dais, cherry log posts, azalea canopy roof, and emerald heart");
        nature.parts.add(b("base_mud", "Garden Base", "MUD_BRICKS", 0, 0.0, 0, 1.34, 0.14, 1.34));
        nature.parts.add(b("base_moss", "Moss Terrace", "MOSS_BLOCK", 0, 0.14, 0, 1.18, 0.12, 1.18));
        nature.parts.add(b("body_chest", "Offering Chest", "OAK_PLANKS", 0, 0.26, 0, 0.72, 0.46, 0.72));
        nature.parts.add(b("core_glow", "Lantern Heart", "OCHRE_FROGLIGHT", 0, 0.48, 0, 0.42, 0.28, 0.42).glow("#86EFAC"));
        nature.parts.add(b("pillar_1", "Shrine Post NW", "CHERRY_LOG", -0.48, 0.24, -0.48, 0.16, 0.90, 0.16));
        nature.parts.add(b("pillar_2", "Shrine Post NE", "CHERRY_LOG", 0.48, 0.24, -0.48, 0.16, 0.90, 0.16));
        nature.parts.add(b("pillar_3", "Shrine Post SW", "CHERRY_LOG", -0.48, 0.24, 0.48, 0.16, 0.90, 0.16));
        nature.parts.add(b("pillar_4", "Shrine Post SE", "CHERRY_LOG", 0.48, 0.24, 0.48, 0.16, 0.90, 0.16));
        nature.parts.add(b("lid_canopy1", "Azalea Canopy", "FLOWERING_AZALEA_LEAVES", 0, 1.10, 0, 1.24, 0.20, 1.24));
        nature.parts.add(b("lid_canopy2", "Blossom Crown", "CHERRY_LEAVES", 0, 1.30, 0, 0.88, 0.18, 0.88).rot(0, 45, 0));
        nature.parts.add(b("lid_tip", "Grove Lantern", "GLOWSTONE", 0, 1.00, 0, 0.28, 0.18, 0.28).glow("#FDE047"));
        nature.parts.add(it("gem_forest", "Emerald Heart", "EMERALD", 0, 1.72, 0, 0.50, 0.50, 0.50).glow("#4ADE80").billboard("CENTER"));
        list.add(nature);

        // 9. Sunken Pirate Treasure
        CrateModelDef pirate = new CrateModelDef("pirate_treasure", "Sunken Pirate Treasure", "Reef sandstone base, banded dark oak sea chest, oxidized copper trim, and gold bullion");
        pirate.parts.add(b("base_sand", "Reef Sand", "SANDSTONE", 0, 0.0, 0, 1.30, 0.14, 1.30));
        pirate.parts.add(b("base_prism", "Coral Slab", "PRISMARINE", 0, 0.14, 0, 1.08, 0.12, 1.08));
        pirate.parts.add(b("body_hull", "Chest Hull", "DARK_OAK_PLANKS", 0, 0.26, 0, 0.94, 0.52, 0.72));
        pirate.parts.add(b("body_gold", "Gold Bullion", "GOLD_BLOCK", 0, 0.68, 0, 0.78, 0.14, 0.56).glow("#FACC15"));
        pirate.parts.add(b("pillar_c1", "Copper Band FL", "OXIDIZED_COPPER", -0.45, 0.26, 0.34, 0.10, 0.56, 0.10));
        pirate.parts.add(b("pillar_c2", "Copper Band FR", "OXIDIZED_COPPER", 0.45, 0.26, 0.34, 0.10, 0.56, 0.10));
        pirate.parts.add(b("pillar_c3", "Copper Band BL", "OXIDIZED_COPPER", -0.45, 0.26, -0.34, 0.10, 0.56, 0.10));
        pirate.parts.add(b("pillar_c4", "Copper Band BR", "OXIDIZED_COPPER", 0.45, 0.26, -0.34, 0.10, 0.56, 0.10));
        pirate.parts.add(b("trim_latch", "Rusted Latch", "IRON_BLOCK", 0, 0.56, 0.38, 0.20, 0.20, 0.08));
        pirate.parts.add(b("lid_barrel1", "Barrel Lid", "SPRUCE_PLANKS", 0, 0.80, 0, 0.98, 0.18, 0.76));
        pirate.parts.add(b("lid_barrel2", "Lid Crest", "DARK_OAK_PLANKS", 0, 0.98, 0, 0.94, 0.12, 0.52));
        pirate.parts.add(b("lid_strap", "Gold Strap", "GOLD_BLOCK", 0, 0.96, 0, 0.18, 0.18, 0.78));
        pirate.parts.add(it("gem_booty", "Sea Trident", "TRIDENT", 0, 1.56, 0, 0.58, 0.58, 0.58).glow("#22D3EE").rot(0, 0, 35));
        pirate.parts.add(it("gem_shell", "Nautilus Relic", "NAUTILUS_SHELL", -0.48, 1.24, 0, 0.34, 0.34, 0.34).glow("#FDE047"));
        list.add(pirate);

        // 10. Celestial Starlight Vault
        CrateModelDef celestial = new CrateModelDef("celestial_relic", "Celestial Starlight Vault", "Octagonal quartz temple dais, gilded pillars, tilted halo ring, and solar star core");
        celestial.parts.add(b("base_calc", "Calcite Base", "CALCITE", 0, 0.0, 0, 1.32, 0.14, 1.32));
        celestial.parts.add(b("base_qtz", "Quartz Oct", "QUARTZ_PILLAR", 0, 0.14, 0, 1.12, 0.14, 1.12).rot(0, 45, 0));
        celestial.parts.add(b("body_heart", "Radiant Core", "OCHRE_FROGLIGHT", 0, 0.34, 0, 0.62, 0.62, 0.62).glow("#FFFBEB"));
        celestial.parts.add(b("pillar_w1", "Angel Pillar NW", "GOLD_BLOCK", -0.46, 0.24, -0.46, 0.14, 0.92, 0.14));
        celestial.parts.add(b("pillar_w2", "Angel Pillar NE", "GOLD_BLOCK", 0.46, 0.24, -0.46, 0.14, 0.92, 0.14));
        celestial.parts.add(b("pillar_w3", "Angel Pillar SW", "GOLD_BLOCK", -0.46, 0.24, 0.46, 0.14, 0.92, 0.14));
        celestial.parts.add(b("pillar_w4", "Angel Pillar SE", "GOLD_BLOCK", 0.46, 0.24, 0.46, 0.14, 0.92, 0.14));
        celestial.parts.add(b("trim_band", "Starlight Ring", "WHITE_STAINED_GLASS", 0, 0.64, 0, 0.88, 0.10, 0.88).rot(0, 45, 0));
        celestial.parts.add(b("lid_halo_1", "Celestial Halo A", "GOLD_BLOCK", 0, 1.18, 0, 0.96, 0.08, 0.14).rot(22, 0, 18).glow("#FFE066"));
        celestial.parts.add(b("lid_halo_2", "Celestial Halo B", "GOLD_BLOCK", 0, 1.18, 0, 0.14, 0.08, 0.96).rot(-18, 0, 22).glow("#FFE066"));
        celestial.parts.add(b("lid_spire", "Starlight Spire", "SEA_LANTERN", 0, 1.04, 0, 0.36, 0.28, 0.36).rot(0, 45, 0).glow("#FFFBEB"));
        celestial.parts.add(it("gem_sun", "Solar Core", "NETHER_STAR", 0, 1.68, 0, 0.62, 0.62, 0.62).glow("#FFFBEB").billboard("CENTER"));
        list.add(celestial);

        return list;
    }

    private static EffectLayer layer(String shape, String particle, String c1, String c2,
                                     double radius, double height, int count, double speed,
                                     double yOffset, int intervalTicks, float dustSize) {
        EffectLayer l = new EffectLayer(shape, particle, c1, c2, radius, height, count, speed, yOffset);
        l.intervalTicks = intervalTicks;
        l.dustSize = dustSize;
        return l;
    }

    public static List<CrateEffectDef> defaultEffects() {
        List<CrateEffectDef> list = new ArrayList<>();

        // Idle-friendly effects: low particle counts, perimeter radii, below hologram zone (y < 1.85)
        CrateEffectDef golden = new CrateEffectDef("golden_aura", "Golden Aura", "Warm rotating ring and subtle floating halo");
        golden.layers.add(layer("RING", "DUST", "#FFD166", "#F59E0B", 1.18, 0.2, 10, 0.02, 0.14, 6, 0.65f));
        golden.layers.add(layer("HALO", "END_ROD", "#FFFFFF", "#FFD166", 0.88, 0.4, 4, 0.01, 1.45, 10, 0.60f));
        list.add(golden);

        CrateEffectDef arcane = new CrateEffectDef("arcane_helix", "Arcane Helix", "Crisp twin rising helix with rotating rune ring");
        arcane.layers.add(layer("DOUBLE_HELIX", "DUST", "#A855F7", "#38BDF8", 1.12, 1.65, 10, 0.03, 0.12, 6, 0.62f));
        arcane.layers.add(layer("RUNE_CIRCLE", "DUST_COLOR_TRANSITION", "#E879F9", "#6366F1", 1.28, 0.2, 10, 0.02, 0.10, 8, 0.60f));
        arcane.sounds.add(new EffectSound("BLOCK_AMETHYST_BLOCK_CHIME", 1.0f, 1.1f, 0));
        list.add(arcane);

        CrateEffectDef burst = new CrateEffectDef("celestial_burst", "Celestial Burst", "Golden star shockwave and firework burst");
        burst.layers.add(layer("STAR", "DUST", "#FFE066", "#FFFFFF", 1.45, 0.3, 14, 0.03, 1.15, 8, 0.75f));
        burst.layers.add(layer("SHOCKWAVE", "DUST_COLOR_TRANSITION", "#FFE066", "#F59E0B", 1.9, 0.2, 12, 0.04, 0.25, 8, 0.75f));
        burst.layers.add(layer("BURST", "FIREWORK", "#FFE066", "#FF6B6B", 1.4, 1.2, 12, 0.18, 1.10, 10, 0.75f));
        burst.sounds.add(new EffectSound("UI_TOAST_CHALLENGE_COMPLETE", 0.9f, 1.0f, 0));
        list.add(burst);

        CrateEffectDef vortex = new CrateEffectDef("void_vortex", "Void Vortex", "Swirling dark portal vortex with tilted orbit rings");
        vortex.layers.add(layer("VORTEX", "DUST", "#7C3AED", "#1E1B4B", 1.32, 1.55, 10, 0.04, 0.12, 6, 0.62f));
        vortex.layers.add(layer("ORBIT_RINGS", "DUST_COLOR_TRANSITION", "#D946EF", "#3B0764", 1.20, 0.9, 10, 0.02, 0.85, 8, 0.58f));
        vortex.layers.add(layer("HALO", "PORTAL", "#C084FC", "#7C3AED", 0.85, 0.4, 4, 0.04, 0.45, 10, 0.60f));
        vortex.sounds.add(new EffectSound("BLOCK_PORTAL_TRIGGER", 0.55f, 1.4f, 0));
        list.add(vortex);

        CrateEffectDef frost = new CrateEffectDef("frost_halo", "Frost Halo", "Chilled snowflake crown and crisp icy ring");
        frost.layers.add(layer("CROWN", "SNOWFLAKE", "#E0F2FE", "#38BDF8", 1.12, 0.65, 8, 0.03, 1.05, 8, 0.60f));
        frost.layers.add(layer("RING", "DUST_COLOR_TRANSITION", "#E0F2FE", "#0284C7", 1.22, 0.2, 10, 0.02, 0.14, 6, 0.60f));
        frost.sounds.add(new EffectSound("BLOCK_GLASS_BREAK", 0.7f, 1.5f, 0));
        list.add(frost);

        CrateEffectDef infernal = new CrateEffectDef("infernal_eruption", "Infernal Eruption", "Flame tornado, ember shockwave, and soul pillars");
        infernal.layers.add(layer("TORNADO", "FLAME", "#FF4500", "#FFD166", 1.05, 1.65, 10, 0.04, 0.12, 6, 0.60f));
        infernal.layers.add(layer("SHOCKWAVE", "DUST_COLOR_TRANSITION", "#FF4500", "#FFD166", 1.55, 0.2, 10, 0.03, 0.15, 8, 0.65f));
        infernal.layers.add(layer("PILLARS", "SOUL_FIRE_FLAME", "#38BDF8", "#FF6B2B", 1.15, 1.55, 8, 0.02, 0.10, 10, 0.60f));
        infernal.sounds.add(new EffectSound("ENTITY_BLAZE_SHOOT", 0.85f, 0.85f, 0));
        list.add(infernal);

        CrateEffectDef quantum = new CrateEffectDef("quantum_pulse", "Quantum Pulse", "Orbital cyan energy rings with spark halo");
        quantum.layers.add(layer("ORBIT_RINGS", "DUST", "#00E5FF", "#38BDF8", 1.25, 0.9, 12, 0.02, 0.85, 6, 0.58f));
        quantum.layers.add(layer("RING", "ELECTRIC_SPARK", "#7DD3FC", "#FFFFFF", 1.10, 0.2, 6, 0.04, 0.20, 10, 0.60f));
        quantum.sounds.add(new EffectSound("BLOCK_BEACON_POWER_SELECT", 0.8f, 1.25f, 0));
        list.add(quantum);

        CrateEffectDef emerald = new CrateEffectDef("emerald_bloom", "Emerald Bloom", "Swirling emerald galaxy and gentle cherry petals");
        emerald.layers.add(layer("GALAXY", "DUST_COLOR_TRANSITION", "#22C55E", "#FDE047", 1.35, 0.35, 12, 0.02, 0.18, 8, 0.60f));
        emerald.layers.add(layer("RAIN", "CHERRY_LEAVES", "#F9A8D4", "#86EFAC", 1.25, 1.85, 5, 0.05, 0.15, 10, 0.60f));
        emerald.sounds.add(new EffectSound("BLOCK_AMETHYST_CLUSTER_CHIME", 0.9f, 1.2f, 0));
        list.add(emerald);

        CrateEffectDef ocean = new CrateEffectDef("ocean_maelstrom", "Ocean Maelstrom", "Deep cyan vortex and floating bubble halo");
        ocean.layers.add(layer("VORTEX", "DUST_COLOR_TRANSITION", "#06B6D4", "#1D4ED8", 1.30, 1.55, 12, 0.03, 0.12, 6, 0.60f));
        ocean.layers.add(layer("HALO", "BUBBLE_POP", "#E0F2FE", "#06B6D4", 1.05, 0.4, 6, 0.03, 0.95, 10, 0.60f));
        ocean.sounds.add(new EffectSound("BLOCK_CONDUIT_ACTIVATE", 0.8f, 1.1f, 0));
        list.add(ocean);

        // Win / Burst effects: celebratory one-shot bursts
        CrateEffectDef solar = new CrateEffectDef("solar_supernova", "Solar Supernova", "Radiant star burst, end-rod orbit rings, and fireworks");
        solar.layers.add(layer("STAR", "DUST", "#FFFBEB", "#FDE047", 1.60, 0.3, 14, 0.03, 1.15, 8, 0.78f));
        solar.layers.add(layer("ORBIT_RINGS", "END_ROD", "#FFFBEB", "#FFD166", 1.25, 1.0, 12, 0.02, 1.05, 8, 0.70f));
        solar.layers.add(layer("BURST", "FIREWORK", "#FFFBEB", "#F59E0B", 1.50, 1.4, 12, 0.18, 1.20, 10, 0.75f));
        solar.sounds.add(new EffectSound("UI_TOAST_CHALLENGE_COMPLETE", 1.0f, 1.05f, 0));
        list.add(solar);

        CrateEffectDef shadow = new CrateEffectDef("shadow_eclipse", "Shadow Eclipse", "Dark witch rune circle, sculk pillars, and shockwave");
        shadow.layers.add(layer("RUNE_CIRCLE", "WITCH", "#9333EA", "#1E1B4B", 1.35, 0.2, 12, 0.02, 0.18, 8, 0.70f));
        shadow.layers.add(layer("PILLARS", "SCULK_SOUL", "#38BDF8", "#9333EA", 1.20, 1.8, 8, 0.03, 0.12, 8, 0.70f));
        shadow.layers.add(layer("SHOCKWAVE", "DUST", "#9333EA", "#D946EF", 1.90, 0.2, 14, 0.04, 0.25, 8, 0.75f));
        shadow.sounds.add(new EffectSound("ENTITY_WARDEN_SONIC_BOOM", 0.65f, 1.2f, 0));
        list.add(shadow);

        CrateEffectDef jackpot = new CrateEffectDef("treasure_jackpot", "Treasure Jackpot", "Totem fountain, golden crown wave, and glittering pulse");
        jackpot.layers.add(layer("FOUNTAIN", "TOTEM_OF_UNDYING", "#FACC15", "#4ADE80", 1.05, 1.8, 14, 0.12, 0.85, 8, 0.70f));
        jackpot.layers.add(layer("CROWN", "DUST", "#FACC15", "#F59E0B", 1.15, 0.6, 12, 0.03, 0.95, 8, 0.72f));
        jackpot.layers.add(layer("HEART_WAVE", "WAX_ON", "#FDE047", "#F59E0B", 1.20, 0.3, 10, 0.02, 1.25, 10, 0.70f));
        jackpot.sounds.add(new EffectSound("ENTITY_PLAYER_LEVELUP", 1.0f, 1.15f, 0));
        list.add(jackpot);

        return list;
    }

    public static List<CrateAnimationDef> defaultAnimations() {
        List<CrateAnimationDef> list = new ArrayList<>();

        // 1. Classic Lift & Spin
        CrateAnimationDef classic = new CrateAnimationDef(
                "classic_lift_spin", "Classic Lift & Spin", "Lifts the lid, spins the gem, then bursts with reward",
                "CUSTOM_TIMELINE", 74, 48
        );
        classic.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "EASE_IN_OUT")
                .sound("BLOCK_CHEST_OPEN", 1.0f, 0.9f));
        classic.keyframes.add(new AnimationKeyframe(18, "lid*", 0, 0.58, 0, -32, 0, 0, 1.06, "BACK_OUT"));
        classic.keyframes.add(new AnimationKeyframe(22, "gem*", 0, 0.65, 0, 0, 180, 0, 1.25, "EASE_IN_OUT")
                .sound("ENTITY_EXPERIENCE_ORB_PICKUP", 0.9f, 1.2f));
        classic.keyframes.add(new AnimationKeyframe(40, "gem*", 0, 1.12, 0, 0, 540, 0, 1.48, "EASE_IN")
                .effect("arcane_helix"));
        classic.keyframes.add(new AnimationKeyframe(48, "lid*", 0, 0.78, 0, -52, 0, 0, 1.12, "ELASTIC")
                .effect("celestial_burst").sound("ENTITY_FIREWORK_ROCKET_BLAST", 1.0f, 1.1f));
        classic.keyframes.add(new AnimationKeyframe(72, "*", 0, 0, 0, 0, 0, 0, 1.0, "SMOOTH_STEP"));
        list.add(classic);

        // 2. Orbit Roulette
        CrateAnimationDef orbit = new CrateAnimationDef(
                "orbit_roulette", "Orbit Roulette", "Rapid rigid-body crate spin culminating in a BACK_OUT burst",
                "ORBIT_REVEAL", 82, 54
        );
        orbit.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "LINEAR")
                .sound("BLOCK_NOTE_BLOCK_PLING", 0.9f, 0.8f));
        orbit.keyframes.add(new AnimationKeyframe(28, "*", 0, 0.45, 0, 0, 360, 0, 1.12, "EASE_IN"));
        orbit.keyframes.add(new AnimationKeyframe(54, "*", 0, 0.85, 0, 0, 1080, 0, 1.24, "BACK_OUT")
                .effect("celestial_burst").sound("ENTITY_PLAYER_LEVELUP", 1.0f, 1.2f));
        orbit.keyframes.add(new AnimationKeyframe(80, "*", 0, 0, 0, 0, 1080, 0, 1.0, "SMOOTH_STEP"));
        list.add(orbit);

        // 3. Meteor Strike
        CrateAnimationDef meteor = new CrateAnimationDef(
                "meteor_strike", "Meteor Strike", "Crashes down from the sky with a seismic shockwave bounce",
                "METEOR_DROP", 70, 42
        );
        meteor.keyframes.add(new AnimationKeyframe(0, "*", 0, 3.0, 0, 0, 0, 0, 0.85, "EASE_IN")
                .sound("ENTITY_FIREWORK_ROCKET_LAUNCH", 1.0f, 0.65f));
        meteor.keyframes.add(new AnimationKeyframe(30, "*", 0, 0.0, 0, 0, 180, 0, 1.26, "BOUNCE")
                .effect("infernal_eruption").sound("ENTITY_GENERIC_EXPLODE", 0.85f, 1.15f));
        meteor.keyframes.add(new AnimationKeyframe(42, "lid*", 0, 0.65, 0, -40, 0, 0, 1.15, "BACK_OUT")
                .effect("celestial_burst"));
        meteor.keyframes.add(new AnimationKeyframe(68, "*", 0, 0, 0, 0, 360, 0, 1.0, "EASE_IN_OUT"));
        list.add(meteor);

        // 4. Royal Ascension
        CrateAnimationDef ascension = new CrateAnimationDef(
                "royal_ascension", "Royal Ascension", "Graceful levitation with golden halos and supernova climax",
                "RISING_CRYSTAL", 86, 56
        );
        ascension.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "SMOOTH_STEP")
                .sound("BLOCK_BEACON_ACTIVATE", 0.9f, 1.1f));
        ascension.keyframes.add(new AnimationKeyframe(28, "*", 0, 0.65, 0, 0, 180, 0, 1.08, "EASE_IN_OUT")
                .effect("golden_aura"));
        ascension.keyframes.add(new AnimationKeyframe(44, "lid*", 0, 0.55, 0, -25, 0, 0, 1.12, "BACK_OUT"));
        ascension.keyframes.add(new AnimationKeyframe(56, "*", 0, 1.15, 0, 0, 540, 0, 1.22, "ELASTIC")
                .effect("solar_supernova").sound("UI_TOAST_CHALLENGE_COMPLETE", 1.0f, 1.0f));
        ascension.keyframes.add(new AnimationKeyframe(84, "*", 0, 0, 0, 0, 720, 0, 1.0, "SMOOTH_STEP"));
        list.add(ascension);

        // 5. Volcanic Eruption
        CrateAnimationDef volcanic = new CrateAnimationDef(
                "volcanic_eruption", "Volcanic Eruption", "Rumbling buildup followed by an explosive elastic lid eruption",
                "EXPLOSION_BURST", 74, 46
        );
        volcanic.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "LINEAR")
                .sound("BLOCK_LAVA_POP", 1.0f, 0.7f));
        volcanic.keyframes.add(new AnimationKeyframe(12, "*", -0.08, 0.05, 0.06, 4, 0, -5, 1.03, "LINEAR"));
        volcanic.keyframes.add(new AnimationKeyframe(22, "*", 0.08, 0.10, -0.06, -5, 0, 6, 1.08, "LINEAR")
                .sound("ENTITY_BLAZE_AMBIENT", 0.9f, 0.8f));
        volcanic.keyframes.add(new AnimationKeyframe(32, "*", -0.06, 0.12, 0.05, 5, 0, -6, 1.14, "BACK_IN"));
        volcanic.keyframes.add(new AnimationKeyframe(46, "lid*", 0, 1.05, 0, -60, 0, 0, 1.20, "ELASTIC")
                .effect("infernal_eruption").sound("ENTITY_GENERIC_EXPLODE", 0.85f, 0.9f));
        volcanic.keyframes.add(new AnimationKeyframe(46, "gem*", 0, 1.10, 0, 0, 360, 0, 1.45, "ELASTIC"));
        volcanic.keyframes.add(new AnimationKeyframe(72, "*", 0, 0, 0, 0, 0, 0, 1.0, "SMOOTH_STEP"));
        list.add(volcanic);

        // 6. Glacial Shatter
        CrateAnimationDef glacial = new CrateAnimationDef(
                "glacial_shatter", "Glacial Shatter", "Crisp crystalline snap rotations with icy frost halo bursts",
                "ROULETTE_SPIN", 72, 46
        );
        glacial.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "BACK_OUT")
                .sound("BLOCK_AMETHYST_BLOCK_BREAK", 1.0f, 1.4f));
        glacial.keyframes.add(new AnimationKeyframe(16, "*", 0, 0.25, 0, 0, 180, 0, 1.06, "BACK_OUT"));
        glacial.keyframes.add(new AnimationKeyframe(32, "*", 0, 0.50, 0, 0, 360, 0, 1.12, "BACK_OUT")
                .effect("frost_halo").sound("BLOCK_GLASS_BREAK", 0.8f, 1.6f));
        glacial.keyframes.add(new AnimationKeyframe(46, "lid*", 0, 0.72, 0, -35, 180, 0, 1.18, "ELASTIC")
                .effect("frost_halo").sound("ENTITY_PLAYER_LEVELUP", 0.9f, 1.5f));
        glacial.keyframes.add(new AnimationKeyframe(70, "*", 0, 0, 0, 0, 360, 0, 1.0, "SMOOTH_STEP"));
        list.add(glacial);

        // 7. Void Implosion
        CrateAnimationDef voidAnim = new CrateAnimationDef(
                "void_implosion", "Void Implosion", "Compresses inward with BACK_IN then violently expands with shadow eclipse",
                "EXPLOSION_BURST", 76, 48
        );
        voidAnim.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "EASE_IN_OUT")
                .sound("ENTITY_ENDERMAN_TELEPORT", 1.0f, 0.7f));
        voidAnim.keyframes.add(new AnimationKeyframe(34, "*", 0, 0.45, 0, 0, 360, 0, 0.42, "BACK_IN")
                .effect("void_vortex"));
        voidAnim.keyframes.add(new AnimationKeyframe(48, "*", 0, 0.65, 0, 0, 720, 0, 1.32, "ELASTIC")
                .effect("shadow_eclipse").sound("ENTITY_WARDEN_SONIC_BOOM", 0.7f, 1.15f));
        voidAnim.keyframes.add(new AnimationKeyframe(74, "*", 0, 0, 0, 0, 720, 0, 1.0, "SMOOTH_STEP"));
        list.add(voidAnim);

        // 8. Quantum Warp
        CrateAnimationDef quantum = new CrateAnimationDef(
                "quantum_warp", "Quantum Warp", "Gyroscopic XYZ multi-axis rotation with smooth energy pulse",
                "ORBIT_REVEAL", 80, 50
        );
        quantum.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "SMOOTH_STEP")
                .sound("BLOCK_BEACON_AMBIENT", 0.9f, 1.4f));
        quantum.keyframes.add(new AnimationKeyframe(25, "*", 0, 0.55, 0, 180, 180, 0, 1.10, "SMOOTH_STEP")
                .effect("quantum_pulse"));
        quantum.keyframes.add(new AnimationKeyframe(50, "*", 0, 0.80, 0, 360, 540, 360, 1.24, "BACK_OUT")
                .effect("quantum_pulse").sound("BLOCK_BEACON_POWER_SELECT", 1.0f, 1.5f));
        quantum.keyframes.add(new AnimationKeyframe(78, "*", 0, 0, 0, 360, 720, 360, 1.0, "SMOOTH_STEP"));
        list.add(quantum);

        // 9. Nature Bloom
        CrateAnimationDef bloom = new CrateAnimationDef(
                "nature_bloom", "Nature Bloom", "Gentle floating sway that blossoms open in a shower of petals",
                "RISING_CRYSTAL", 82, 52
        );
        bloom.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "SMOOTH_STEP")
                .sound("BLOCK_AZALEA_LEAVES_PLACE", 1.0f, 1.1f));
        bloom.keyframes.add(new AnimationKeyframe(26, "*", 0, 0.35, 0, 0, 90, 6, 1.05, "SMOOTH_STEP")
                .effect("emerald_bloom"));
        bloom.keyframes.add(new AnimationKeyframe(52, "lid*", 0, 0.68, 0, -28, 0, 0, 1.16, "ELASTIC")
                .effect("emerald_bloom").sound("BLOCK_AMETHYST_CLUSTER_CHIME", 1.0f, 1.2f));
        bloom.keyframes.add(new AnimationKeyframe(52, "gem*", 0, 0.90, 0, 0, 360, 0, 1.38, "BACK_OUT"));
        bloom.keyframes.add(new AnimationKeyframe(80, "*", 0, 0, 0, 0, 360, 0, 1.0, "SMOOTH_STEP"));
        list.add(bloom);

        // 10. Pirate Jackpot
        CrateAnimationDef pirate = new CrateAnimationDef(
                "pirate_jackpot", "Pirate Jackpot", "Double bouncing chest hops before flinging the lid open for treasure",
                "CUSTOM_TIMELINE", 74, 46
        );
        pirate.keyframes.add(new AnimationKeyframe(0, "*", 0, 0, 0, 0, 0, 0, 1.0, "LINEAR")
                .sound("BLOCK_WOOD_HIT", 1.0f, 0.8f));
        pirate.keyframes.add(new AnimationKeyframe(14, "*", 0, 0.38, 0, 0, 0, -6, 1.06, "BOUNCE"));
        pirate.keyframes.add(new AnimationKeyframe(28, "*", 0, 0.0, 0, 0, 0, 6, 1.02, "BOUNCE")
                .sound("BLOCK_CHEST_OPEN", 1.0f, 0.85f));
        pirate.keyframes.add(new AnimationKeyframe(46, "lid*", 0, 0.72, 0, -65, 0, 0, 1.14, "BACK_OUT")
                .effect("treasure_jackpot").sound("ENTITY_PLAYER_LEVELUP", 1.0f, 1.1f));
        pirate.keyframes.add(new AnimationKeyframe(46, "gem*", 0, 0.95, 0, 0, 360, 0, 1.4, "ELASTIC"));
        pirate.keyframes.add(new AnimationKeyframe(72, "*", 0, 0, 0, 0, 0, 0, 1.0, "SMOOTH_STEP"));
        list.add(pirate);

        return list;
    }

    public static List<CrateDefinition> defaultCrates() {
        List<CrateDefinition> list = new ArrayList<>();

        list.add(makeCrate(
                "royal_crate", "<gold><bold>Royal Crate",
                "Gilded marble chest overflowing with royal treasure.",
                "TRIPWIRE_HOOK", "<gold><bold>Royal Crate Key", "<gold>", "<gold>",
                "royal_chest", "golden_aura", "arcane_helix", "celestial_burst", "classic_lift_spin",
                List.of(
                        reward("r_diamonds", "<aqua>Diamond Bundle", "DIAMOND", 8, 40.0, "#38BDF8", false),
                        reward("r_emeralds", "<green>Emerald Cache", "EMERALD", 16, 35.0, "#4ADE80", false),
                        reward("r_gapples", "<gold>Golden Apples", "GOLDEN_APPLE", 6, 18.0, "#FFD166", false),
                        reward("r_star", "<light_purple><bold>Nether Star", "NETHER_STAR", 1, 5.0, "#E879F9", true),
                        reward("r_god", "<gold><bold>Enchanted Golden Apple", "ENCHANTED_GOLDEN_APPLE", 2, 2.0, "#F59E0B", true)
                )
        ));

        list.add(makeCrate(
                "crystal_crate", "<light_purple><bold>Crystal Crate",
                "Arcane amethyst pedestal imbued with echoing enchantments.",
                "AMETHYST_SHARD", "<light_purple><bold>Crystal Key", "<light_purple>", "<light_purple>",
                "crystal_pedestal", "arcane_helix", "arcane_helix", "celestial_burst", "classic_lift_spin",
                List.of(
                        reward("c_shards", "<light_purple>Amethyst Shards", "AMETHYST_SHARD", 24, 38.0, "#C084FC", false),
                        reward("c_lapis", "<blue>Lapis Lazuli", "LAPIS_LAZULI", 32, 30.0, "#60A5FA", false),
                        reward("c_xp", "<green>XP Bottles", "EXPERIENCE_BOTTLE", 16, 20.0, "#4ADE80", false),
                        reward("c_echo", "<dark_aqua><bold>Echo Shards", "ECHO_SHARD", 4, 9.0, "#38BDF8", true),
                        reward("c_book", "<light_purple><bold>Netherite Upgrade", "NETHERITE_UPGRADE_SMITHING_TEMPLATE", 1, 3.0, "#E879F9", true)
                )
        ));

        list.add(makeCrate(
                "tech_crate", "<aqua><bold>Tech Crate",
                "Futuristic quantum reactor housing high-tech rewards.",
                "REDSTONE", "<aqua><bold>Quantum Key", "<aqua>", "<aqua>",
                "tech_core", "quantum_pulse", "quantum_pulse", "solar_supernova", "quantum_warp",
                List.of(
                        reward("t_iron", "<white>Iron Blocks", "IRON_BLOCK", 6, 38.0, "#CBD5E1", false),
                        reward("t_redstone", "<red>Redstone Blocks", "REDSTONE_BLOCK", 8, 28.0, "#EF4444", false),
                        reward("t_lantern", "<aqua>Sea Lanterns", "SEA_LANTERN", 12, 20.0, "#38BDF8", false),
                        reward("t_conduit", "<aqua><bold>Conduit", "CONDUIT", 1, 10.0, "#00E5FF", true),
                        reward("t_beacon", "<yellow><bold>Beacon", "BEACON", 1, 4.0, "#FDE047", true)
                )
        ));

        list.add(makeCrate(
                "ancient_crate", "<dark_aqua><bold>Ancient Crate",
                "Overgrown temple altar hiding lost relics of the past.",
                "PRISMARINE_SHARD", "<dark_aqua><bold>Relic Key", "<dark_aqua>", "<dark_aqua>",
                "ancient_altar", "emerald_bloom", "arcane_helix", "treasure_jackpot", "nature_bloom",
                List.of(
                        reward("a_moss", "<green>Moss Blocks", "MOSS_BLOCK", 32, 35.0, "#4ADE80", false),
                        reward("a_gold", "<gold>Gold Ingots", "GOLD_INGOT", 16, 30.0, "#FFD166", false),
                        reward("a_prism", "<dark_aqua>Prismarine Crystals", "PRISMARINE_CRYSTALS", 16, 22.0, "#5EEAD4", false),
                        reward("a_totem", "<gold><bold>Totem of Undying", "TOTEM_OF_UNDYING", 1, 9.0, "#FACC15", true),
                        reward("a_heavy", "<aqua><bold>Heavy Core", "HEAVY_CORE", 1, 4.0, "#38BDF8", true)
                )
        ));

        list.add(makeCrate(
                "infernal_crate", "<red><bold>Infernal Crate",
                "Volcanic Nether forge burning with molten riches.",
                "BLAZE_ROD", "<red><bold>Infernal Key", "<red>", "<red>",
                "infernal_forge", "infernal_eruption", "infernal_eruption", "celestial_burst", "volcanic_eruption",
                List.of(
                        reward("i_blaze", "<gold>Blaze Rods", "BLAZE_ROD", 12, 36.0, "#FB923C", false),
                        reward("i_quartz", "<white>Nether Quartz", "QUARTZ", 48, 30.0, "#E2E8F0", false),
                        reward("i_magma", "<red>Magma Cream", "MAGMA_CREAM", 16, 20.0, "#FF6B2B", false),
                        reward("i_debris", "<dark_gray><bold>Ancient Debris", "ANCIENT_DEBRIS", 2, 10.0, "#A8A29E", true),
                        reward("i_ingot", "<dark_purple><bold>Netherite Ingot", "NETHERITE_INGOT", 1, 4.0, "#C084FC", true)
                )
        ));

        list.add(makeCrate(
                "glacial_crate", "<blue><bold>Glacial Crate",
                "Frozen vault forged deep within ancient ice peaks.",
                "BLUE_ICE", "<aqua><bold>Glacial Key", "<aqua>", "<aqua>",
                "glacial_vault", "frost_halo", "frost_halo", "celestial_burst", "glacial_shatter",
                List.of(
                        reward("g_blueice", "<aqua>Blue Ice", "BLUE_ICE", 16, 38.0, "#7DD3FC", false),
                        reward("g_diamond", "<aqua>Diamonds", "DIAMOND", 6, 30.0, "#38BDF8", false),
                        reward("g_dblock", "<aqua>Diamond Block", "DIAMOND_BLOCK", 1, 20.0, "#0EA5E9", false),
                        reward("g_trident", "<aqua><bold>Frost Trident", "TRIDENT", 1, 8.0, "#22D3EE", true),
                        reward("g_god", "<gold><bold>Enchanted Golden Apple", "ENCHANTED_GOLDEN_APPLE", 2, 4.0, "#F59E0B", true)
                )
        ));

        list.add(makeCrate(
                "void_crate", "<dark_purple><bold>Void Crate",
                "Ender monolith channeling dark dimensional energy.",
                "ENDER_EYE", "<dark_purple><bold>Void Key", "<dark_purple>", "<dark_purple>",
                "void_obelisk", "void_vortex", "void_vortex", "shadow_eclipse", "void_implosion",
                List.of(
                        reward("v_pearls", "<dark_aqua>Ender Pearls", "ENDER_PEARL", 16, 35.0, "#14B8A6", false),
                        reward("v_obs", "<dark_purple>Crying Obsidian", "CRYING_OBSIDIAN", 12, 30.0, "#A855F7", false),
                        reward("v_shulker", "<light_purple>Shulker Shells", "SHULKER_SHELL", 2, 22.0, "#D946EF", false),
                        reward("v_elytra", "<light_purple><bold>Elytra", "ELYTRA", 1, 5.0, "#E879F9", true),
                        reward("v_breath", "<dark_purple><bold>Dragon's Breath", "DRAGON_BREATH", 8, 8.0, "#9333EA", true)
                )
        ));

        list.add(makeCrate(
                "nature_crate", "<green><bold>Nature Crate",
                "Serene blossom shrine overflowing with verdant gifts.",
                "EMERALD", "<green><bold>Nature Key", "<green>", "<green>",
                "nature_shrine", "emerald_bloom", "emerald_bloom", "treasure_jackpot", "nature_bloom",
                List.of(
                        reward("n_emerald", "<green>Emeralds", "EMERALD", 20, 38.0, "#4ADE80", false),
                        reward("n_honey", "<gold>Honey Blocks", "HONEY_BLOCK", 8, 28.0, "#FACC15", false),
                        reward("n_cherry", "<light_purple>Cherry Logs", "CHERRY_LOG", 32, 20.0, "#F9A8D4", false),
                        reward("n_gapple", "<gold><bold>Golden Apples", "GOLDEN_APPLE", 8, 10.0, "#FFD166", true),
                        reward("n_totem", "<green><bold>Totem of Undying", "TOTEM_OF_UNDYING", 1, 4.0, "#22C55E", true)
                )
        ));

        list.add(makeCrate(
                "pirate_crate", "<yellow><bold>Pirate Crate",
                "Sunken sea chest stuffed with gold doubloons and ocean relics.",
                "NAUTILUS_SHELL", "<yellow><bold>Pirate Key", "<yellow>", "<yellow>",
                "pirate_treasure", "ocean_maelstrom", "ocean_maelstrom", "treasure_jackpot", "pirate_jackpot",
                List.of(
                        reward("p_gold", "<gold>Gold Blocks", "GOLD_BLOCK", 4, 36.0, "#FACC15", false),
                        reward("p_naut", "<aqua>Nautilus Shells", "NAUTILUS_SHELL", 4, 30.0, "#38BDF8", false),
                        reward("p_heart", "<dark_aqua>Heart of the Sea", "HEART_OF_THE_SEA", 1, 20.0, "#06B6D4", false),
                        reward("p_trident", "<aqua><bold>Ocean Trident", "TRIDENT", 1, 9.0, "#22D3EE", true),
                        reward("p_sponge", "<yellow><bold>Wet Sponge Cache", "SPONGE", 16, 5.0, "#FDE047", true)
                )
        ));

        list.add(makeCrate(
                "celestial_crate", "<white><bold>Celestial Crate",
                "Radiant starlight vault descending from the heavens.",
                "NETHER_STAR", "<white><bold>Celestial Key", "<yellow>", "<yellow>",
                "celestial_relic", "golden_aura", "arcane_helix", "solar_supernova", "royal_ascension",
                List.of(
                        reward("s_dblock", "<aqua>Diamond Blocks", "DIAMOND_BLOCK", 3, 34.0, "#38BDF8", false),
                        reward("s_emblock", "<green>Emerald Blocks", "EMERALD_BLOCK", 4, 28.0, "#4ADE80", false),
                        reward("s_gapple", "<gold>Golden Apples", "GOLDEN_APPLE", 12, 22.0, "#FFD166", false),
                        reward("s_star", "<yellow><bold>Nether Stars", "NETHER_STAR", 2, 10.0, "#FFFBEB", true),
                        reward("s_god", "<gold><bold>Enchanted Golden Apples", "ENCHANTED_GOLDEN_APPLE", 4, 6.0, "#F59E0B", true)
                )
        ));

        return list;
    }
}
