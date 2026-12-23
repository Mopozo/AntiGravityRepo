package com.mopo.crates.api;

import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.PlacedCrate;

import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class MopoCratesRegistry {
    private final Map<String, CrateDefinition> crates = new ConcurrentHashMap<>();
    private final Map<String, CrateModelDef> models = new ConcurrentHashMap<>();
    private final Map<String, CrateEffectDef> effects = new ConcurrentHashMap<>();
    private final Map<String, CrateAnimationDef> animations = new ConcurrentHashMap<>();
    private final Map<String, PlacedCrate> placedCrates = new ConcurrentHashMap<>();

    private final Map<String, CustomEffectHandler> customEffects = new ConcurrentHashMap<>();
    private final Map<String, CustomAnimationPlayer> customAnimations = new ConcurrentHashMap<>();

    public static String norm(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    public Map<String, CrateDefinition> cratesMap() { return crates; }
    public Map<String, CrateModelDef> modelsMap() { return models; }
    public Map<String, CrateEffectDef> effectsMap() { return effects; }
    public Map<String, CrateAnimationDef> animationsMap() { return animations; }
    public Map<String, PlacedCrate> placedCratesMap() { return placedCrates; }

    public Collection<CrateDefinition> getCrates() { return Collections.unmodifiableCollection(crates.values()); }
    public Optional<CrateDefinition> getCrate(String id) { return Optional.ofNullable(crates.get(norm(id))); }
    public void putCrate(CrateDefinition c) { c.normalize(); c.id = norm(c.id); crates.put(c.id, c); }
    public CrateDefinition removeCrate(String id) { return crates.remove(norm(id)); }

    public Collection<CrateModelDef> getModels() { return Collections.unmodifiableCollection(models.values()); }
    public Optional<CrateModelDef> getModel(String id) { return Optional.ofNullable(models.get(norm(id))); }
    public void putModel(CrateModelDef m) { m.normalize(); m.id = norm(m.id); models.put(m.id, m); }
    public CrateModelDef removeModel(String id) { return models.remove(norm(id)); }

    public Collection<CrateEffectDef> getEffects() { return Collections.unmodifiableCollection(effects.values()); }
    public Optional<CrateEffectDef> getEffect(String id) { return Optional.ofNullable(effects.get(norm(id))); }
    public void putEffect(CrateEffectDef e) { e.normalize(); e.id = norm(e.id); effects.put(e.id, e); }
    public CrateEffectDef removeEffect(String id) { return effects.remove(norm(id)); }

    public Collection<CrateAnimationDef> getAnimations() { return Collections.unmodifiableCollection(animations.values()); }
    public Optional<CrateAnimationDef> getAnimation(String id) { return Optional.ofNullable(animations.get(norm(id))); }
    public void putAnimation(CrateAnimationDef a) { a.normalize(); a.id = norm(a.id); animations.put(a.id, a); }
    public CrateAnimationDef removeAnimation(String id) { return animations.remove(norm(id)); }

    public Collection<PlacedCrate> getPlacedCrates() { return Collections.unmodifiableCollection(placedCrates.values()); }
    public Optional<PlacedCrate> getPlacedCrate(String id) { return Optional.ofNullable(placedCrates.get(id)); }
    public void putPlacedCrate(PlacedCrate p) { placedCrates.put(p.id, p); }
    public PlacedCrate removePlacedCrate(String id) { return placedCrates.remove(id); }

    public void registerCustomEffect(String id, CustomEffectHandler handler) {
        if (id != null && handler != null) customEffects.put(norm(id), handler);
    }

    public CustomEffectHandler getCustomEffect(String id) {
        return id == null ? null : customEffects.get(norm(id));
    }

    public void registerCustomAnimation(String id, CustomAnimationPlayer player) {
        if (id != null && player != null) customAnimations.put(norm(id), player);
    }

    public CustomAnimationPlayer getCustomAnimation(String id) {
        return id == null ? null : customAnimations.get(norm(id));
    }

    public void clearDataOnly() {
        crates.clear();
        models.clear();
        effects.clear();
        animations.clear();
        placedCrates.clear();
    }
}
