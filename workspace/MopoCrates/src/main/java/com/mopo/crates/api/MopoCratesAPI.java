package com.mopo.crates.api;

import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateModelDef;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Optional;

/**
 * Public API exposed by MopoCrates (via Bukkit ServicesManager and MopoCratesPlugin.getAPI())
 * allowing plugins to register custom crates, models, effects, animations, and manage virtual keys.
 */
public interface MopoCratesAPI {
    Collection<CrateDefinition> getCrates();
    Optional<CrateDefinition> getCrate(String id);
    void saveCrate(CrateDefinition crate);
    boolean deleteCrate(String id);

    Collection<CrateModelDef> getModels();
    Optional<CrateModelDef> getModel(String id);
    void registerModel(CrateModelDef model);

    Collection<CrateEffectDef> getEffects();
    Optional<CrateEffectDef> getEffect(String id);
    void registerEffect(CrateEffectDef effect);
    void registerCustomEffect(String id, CustomEffectHandler handler);

    Collection<CrateAnimationDef> getAnimations();
    Optional<CrateAnimationDef> getAnimation(String id);
    void registerAnimation(CrateAnimationDef animation);
    void registerCustomAnimation(String id, CustomAnimationPlayer player);

    int getVirtualKeys(Player player, String crateId);
    void addVirtualKeys(Player player, String crateId, int amount);
    boolean takeVirtualKeys(Player player, String crateId, int amount);
}
