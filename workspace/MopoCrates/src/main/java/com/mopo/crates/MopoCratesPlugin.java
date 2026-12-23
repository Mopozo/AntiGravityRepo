package com.mopo.crates;

import agent.agentLib.gui.GuiListener;
import agent.agentLib.input.ChatPromptManager;
import com.mopo.crates.api.CustomAnimationPlayer;
import com.mopo.crates.api.CustomEffectHandler;
import com.mopo.crates.api.MopoCratesAPI;
import com.mopo.crates.api.MopoCratesRegistry;
import com.mopo.crates.bridge.CrateBridgeHandler;
import com.mopo.crates.command.MopoCratesCommands;
import com.mopo.crates.engine.CrateOpeningService;
import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.storage.CrateDataStore;
import com.mopo.crates.storage.PlayerKeyStorage;
import com.mopo.crates.world.CrateInteractListener;
import com.mopo.crates.world.DisplayModelRenderer;
import com.mopo.crates.world.EffectPlayer;
import com.mopo.crates.world.SoundHook;
import com.mopo.crates.model.PlacedCrate;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class MopoCratesPlugin extends JavaPlugin implements MopoCratesAPI {
    private static MopoCratesPlugin instance;

    private MopoCratesRegistry registry;
    private CrateDataStore dataStore;
    private PlayerKeyStorage keyStorage;
    private EffectPlayer effectPlayer;
    private DisplayModelRenderer renderer;
    private CrateOpeningService openingService;
    private ChatPromptManager chatPrompts;
    private int autosaveTaskId = -1;
    private int previewDurationTicks = 300;

    public static MopoCratesAPI getAPI() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.registry = new MopoCratesRegistry();
        this.dataStore = new CrateDataStore(getDataFolder().toPath(), getLogger());
        this.keyStorage = new PlayerKeyStorage(getDataFolder().toPath(), getLogger());
        this.effectPlayer = new EffectPlayer(this, registry,
                getConfig().getDouble("viewer-radius", 24.0),
                getConfig().getInt("max-viewers-per-tick", 32));
        this.renderer = new DisplayModelRenderer(this, registry);
        this.openingService = new CrateOpeningService(this, registry, keyStorage, renderer, effectPlayer);
        this.renderer.setOpeningGuard(id -> openingService.isPlacedAnimating(id));
        this.chatPrompts = new ChatPromptManager(this);

        applyConfigValues();
        dataStore.loadAll(registry);

        getServer().getPluginManager().registerEvents(chatPrompts, this);
        getServer().getPluginManager().registerEvents(keyStorage, this);
        getServer().getPluginManager().registerEvents(new CrateInteractListener(this), this);

        CrateBridgeHandler bridge = new CrateBridgeHandler(this);
        getServer().getMessenger().registerIncomingPluginChannel(this, CrateBridgeHandler.CHANNEL, bridge);
        getServer().getMessenger().registerOutgoingPluginChannel(this, CrateBridgeHandler.CHANNEL);

        Bukkit.getServicesManager().register(MopoCratesAPI.class, this, this, ServicePriority.Normal);
        MopoCratesCommands.register(this);

        renderer.spawnAllLoadedChunks();
        openingService.startTicker();
        scheduleAutosave();

        getLogger().info("MopoCrates enabled (" + registry.getCrates().size() + " crates, "
                + registry.getModels().size() + " models, "
                + registry.getEffects().size() + " effects, "
                + registry.getAnimations().size() + " animations).");
    }

    @Override
    public void onDisable() {
        if (autosaveTaskId != -1) {
            Bukkit.getScheduler().cancelTask(autosaveTaskId);
            autosaveTaskId = -1;
        }
        if (openingService != null) {
            openingService.finishAllImmediately();
        }
        if (renderer != null) {
            renderer.despawnAll();
        }
        if (keyStorage != null) {
            keyStorage.saveAllDirtySync();
        }
        if (dataStore != null && registry != null) {
            dataStore.savePlacedCratesSync(registry);
        }
        getServer().getMessenger().unregisterIncomingPluginChannel(this, CrateBridgeHandler.CHANNEL);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, CrateBridgeHandler.CHANNEL);
        Bukkit.getServicesManager().unregister(MopoCratesAPI.class, this);
    }

    public void reloadAll() {
        reloadConfig();
        SoundHook.resetHook();
        applyConfigValues();
        dataStore.loadAll(registry);
        renderer.spawnAllLoadedChunks();
        scheduleAutosave();
    }

    private void applyConfigValues() {
        previewDurationTicks = Math.max(20, getConfig().getInt("preview-duration-seconds", 15) * 20);
        effectPlayer.updateLimits(
                getConfig().getDouble("viewer-radius", 24.0),
                getConfig().getInt("max-viewers-per-tick", 32)
        );
        effectPlayer.updatePerformanceSettings(
                getConfig().getInt("performance.max-particles-per-tick", 160),
                getConfig().getInt("performance.max-particles-per-layer", 48),
                getConfig().getDouble("performance.idle-particle-multiplier", 1.0),
                getConfig().getBoolean("performance.distance-lod", true)
        );
        renderer.updateDisplaySettings(
                (float) getConfig().getDouble("performance.display-view-range", 0.5),
                getConfig().getDouble("defaults.interaction-width", 1.35),
                getConfig().getDouble("defaults.interaction-height", 1.65)
        );
        openingService.setIdleTickInterval(getConfig().getInt("performance.idle-tick-interval", 4));
    }

    private void scheduleAutosave() {
        if (autosaveTaskId != -1) {
            Bukkit.getScheduler().cancelTask(autosaveTaskId);
        }
        long period = Math.max(60L, getConfig().getLong("autosave-interval-seconds", 300L)) * 20L;
        autosaveTaskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(this, () ->
                keyStorage.saveAllDirtyAsync(), period, period);
    }

    public MopoCratesRegistry registry() { return registry; }
    public CrateDataStore dataStore() { return dataStore; }
    public PlayerKeyStorage keyStorage() { return keyStorage; }
    public EffectPlayer effectPlayer() { return effectPlayer; }
    public DisplayModelRenderer renderer() { return renderer; }
    public CrateOpeningService openingService() { return openingService; }
    public ChatPromptManager chatPrompts() { return chatPrompts; }
    public int previewDurationTicks() { return previewDurationTicks; }

    public PlacedCrate placeCrateAt(String crateId, Location loc) {
        if (crateId == null || loc == null || loc.getWorld() == null) return null;
        PlacedCrate placed = new PlacedCrate(UUID.randomUUID().toString().substring(0, 8), crateId, loc);
        List<String> existingIds = new ArrayList<>();
        for (PlacedCrate pc : registry.getPlacedCrates()) {
            if (pc.isAtBlock(placed.worldName, placed.blockX(), placed.blockY(), placed.blockZ())) {
                existingIds.add(pc.id);
            }
        }
        for (String oldId : existingIds) {
            registry.removePlacedCrate(oldId);
            renderer.removePlacedPermanently(oldId);
        }
        registry.putPlacedCrate(placed);
        dataStore.savePlacedCratesAsync(registry);
        renderer.spawnPlaced(placed);
        return placed;
    }

    // --- MopoCratesAPI Implementation ---
    @Override public Collection<CrateDefinition> getCrates() { return registry.getCrates(); }
    @Override public Optional<CrateDefinition> getCrate(String id) { return registry.getCrate(id); }
    @Override public void saveCrate(CrateDefinition crate) {
        registry.putCrate(crate);
        dataStore.saveCrateAsync(crate);
        renderer.respawnByCrateId(crate.id);
    }
    @Override public boolean deleteCrate(String id) {
        CrateDefinition rem = registry.removeCrate(id);
        if (rem != null) {
            dataStore.deleteCrateAsync(rem.id);
            return true;
        }
        return false;
    }

    @Override public Collection<CrateModelDef> getModels() { return registry.getModels(); }
    @Override public Optional<CrateModelDef> getModel(String id) { return registry.getModel(id); }
    @Override public void registerModel(CrateModelDef model) {
        registry.putModel(model);
        dataStore.saveModelAsync(model);
    }

    @Override public Collection<CrateEffectDef> getEffects() { return registry.getEffects(); }
    @Override public Optional<CrateEffectDef> getEffect(String id) { return registry.getEffect(id); }
    @Override public void registerEffect(CrateEffectDef effect) {
        registry.putEffect(effect);
        dataStore.saveEffectAsync(effect);
    }
    @Override public void registerCustomEffect(String id, CustomEffectHandler handler) {
        registry.registerCustomEffect(id, handler);
    }

    @Override public Collection<CrateAnimationDef> getAnimations() { return registry.getAnimations(); }
    @Override public Optional<CrateAnimationDef> getAnimation(String id) { return registry.getAnimation(id); }
    @Override public void registerAnimation(CrateAnimationDef animation) {
        registry.putAnimation(animation);
        dataStore.saveAnimationAsync(animation);
    }
    @Override public void registerCustomAnimation(String id, CustomAnimationPlayer player) {
        registry.registerCustomAnimation(id, player);
    }

    @Override public int getVirtualKeys(Player player, String crateId) {
        return keyStorage.getKeys(player.getUniqueId(), crateId);
    }
    @Override public void addVirtualKeys(Player player, String crateId, int amount) {
        keyStorage.addKeys(player.getUniqueId(), crateId, amount);
    }
    @Override public boolean takeVirtualKeys(Player player, String crateId, int amount) {
        return keyStorage.takeKeys(player.getUniqueId(), crateId, amount);
    }
}
