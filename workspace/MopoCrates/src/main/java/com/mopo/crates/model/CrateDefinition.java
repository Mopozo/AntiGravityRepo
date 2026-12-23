package com.mopo.crates.model;

import java.util.ArrayList;
import java.util.List;

public class CrateDefinition {
    public String id = "new_crate";
    public String displayName = "<gold><bold>New Crate";
    public String description = "Customizable display-entity crate";
    public KeyMode keyMode = KeyMode.BOTH;
    public int cooldownSeconds = 0;
    public String permission = "";
    public String keyMaterial = "TRIPWIRE_HOOK";
    public String keyDisplayName = "<gold>Crate Key";
    public List<String> keyLore = new ArrayList<>(List.of("<gray>Use this key at the crate!"));
    public boolean keyGlow = true;
    public boolean hologramEnabled = true;
    public double hologramOffsetY = 2.55;
    public List<String> hologramLines = new ArrayList<>(List.of(
            "<gold><bold>CRATE",
            "<gray>Right-Click to Open",
            "<yellow>Left-Click to Preview"
    ));
    public String modelId = "royal_chest";
    public String idleEffectId = "golden_aura";
    public String openEffectId = "arcane_helix";
    public String winEffectId = "celestial_burst";
    public String animationId = "classic_lift_spin";
    public List<CrateReward> rewards = new ArrayList<>();

    public CrateDefinition() {
    }

    public CrateDefinition(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public double totalWeight() {
        double sum = 0.0;
        if (rewards != null) {
            for (CrateReward r : rewards) {
                if (r != null && r.weight > 0.0) sum += r.weight;
            }
        }
        return sum;
    }

    public void normalize() {
        if (id == null || id.isBlank()) id = "crate_" + System.currentTimeMillis();
        if (displayName == null) displayName = id;
        if (description == null) description = "";
        if (keyMode == null) keyMode = KeyMode.BOTH;
        if (permission == null) permission = "";
        if (keyMaterial == null || keyMaterial.isBlank()) keyMaterial = "TRIPWIRE_HOOK";
        if (keyDisplayName == null) keyDisplayName = displayName + " <gray>Key";
        if (keyLore == null) keyLore = new ArrayList<>();
        if (hologramLines == null) hologramLines = new ArrayList<>();
        if (modelId == null) modelId = "";
        if (idleEffectId == null) idleEffectId = "";
        if (openEffectId == null) openEffectId = "";
        if (winEffectId == null) winEffectId = "";
        if (animationId == null) animationId = "";
        if (rewards == null) rewards = new ArrayList<>();
    }
}
