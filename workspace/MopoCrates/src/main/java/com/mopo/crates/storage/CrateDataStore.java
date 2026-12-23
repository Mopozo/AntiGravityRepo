package com.mopo.crates.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mopo.crates.api.MopoCratesRegistry;
import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.PlacedCrate;
import agent.agentLib.yml.AgentYaml;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.stream.Stream;

public class CrateDataStore {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final int PRESET_VERSION = 3;
    private static final Type PLACED_LIST_TYPE = new TypeToken<List<PlacedCrate>>() {}.getType();

    private final Path rootDir;
    private final Path cratesDir;
    private final Path modelsDir;
    private final Path effectsDir;
    private final Path animationsDir;
    private final Path placedFile;
    private final Path presetVersionFile;
    private final Logger logger;

    public CrateDataStore(Path dataFolder, Logger logger) {
        this.rootDir = dataFolder;
        this.cratesDir = dataFolder.resolve("crates");
        this.modelsDir = dataFolder.resolve("models");
        this.effectsDir = dataFolder.resolve("effects");
        this.animationsDir = dataFolder.resolve("animations");
        this.placedFile = dataFolder.resolve("placed-crates.json");
        this.presetVersionFile = dataFolder.resolve("presets-version.txt");
        this.logger = logger;
    }

    public void ensureDirs() {
        try {
            Files.createDirectories(cratesDir);
            Files.createDirectories(modelsDir);
            Files.createDirectories(effectsDir);
            Files.createDirectories(animationsDir);
        } catch (IOException e) {
            logger.warning("Failed creating MopoCrates data directories: " + e.getMessage());
        }
    }

    public void loadAll(MopoCratesRegistry registry) {
        ensureDirs();
        registry.clearDataOnly();

        loadFolder(modelsDir, CrateModelDef.class, registry::putModel);
        loadFolder(effectsDir, CrateEffectDef.class, registry::putEffect);
        loadFolder(animationsDir, CrateAnimationDef.class, registry::putAnimation);
        loadFolder(cratesDir, CrateDefinition.class, registry::putCrate);

        int storedVersion = readPresetVersion();
        syncBuiltInPresets(registry, storedVersion < PRESET_VERSION);

        if (Files.exists(placedFile)) {
            try {
                String raw = Files.readString(placedFile, StandardCharsets.UTF_8);
                List<PlacedCrate> list = GSON.fromJson(raw, PLACED_LIST_TYPE);
                if (list != null) {
                    Map<String, PlacedCrate> deduped = new LinkedHashMap<>();
                    int dupCount = 0;
                    for (PlacedCrate p : list) {
                        if (p != null && p.id != null && p.crateId != null && p.worldName != null) {
                            String blockKey = p.worldName.toLowerCase(Locale.ROOT) + ":" + p.blockX() + "," + p.blockY() + "," + p.blockZ();
                            if (deduped.put(blockKey, p) != null) {
                                dupCount++;
                            }
                        }
                    }
                    for (PlacedCrate p : deduped.values()) {
                        registry.putPlacedCrate(p);
                    }
                    if (dupCount > 0) {
                        logger.info("Removed " + dupCount + " duplicate placed crate(s) sharing the same block location.");
                        savePlacedCratesAsync(registry);
                    }
                }
            } catch (Exception e) {
                logger.warning("Failed loading placed-crates.json: " + e.getMessage());
            }
        }
    }

    public String resetBuiltInPresets(MopoCratesRegistry registry) {
        ensureDirs();
        return syncBuiltInPresets(registry, true);
    }

    private String syncBuiltInPresets(MopoCratesRegistry registry, boolean overwriteBuiltIns) {
        List<CrateModelDef> models = DefaultPresets.defaultModels();
        List<CrateEffectDef> effects = DefaultPresets.defaultEffects();
        List<CrateAnimationDef> anims = DefaultPresets.defaultAnimations();
        List<CrateDefinition> crates = DefaultPresets.defaultCrates();

        int mCount = 0;
        for (CrateModelDef m : models) {
            if (overwriteBuiltIns || registry.getModel(m.id).isEmpty()) {
                registry.putModel(m);
                saveModelSync(m);
                mCount++;
            }
        }
        int eCount = 0;
        for (CrateEffectDef e : effects) {
            if (overwriteBuiltIns || registry.getEffect(e.id).isEmpty()) {
                registry.putEffect(e);
                saveEffectSync(e);
                eCount++;
            }
        }
        int aCount = 0;
        for (CrateAnimationDef a : anims) {
            if (overwriteBuiltIns || registry.getAnimation(a.id).isEmpty()) {
                registry.putAnimation(a);
                saveAnimationSync(a);
                aCount++;
            }
        }
        int cCount = 0;
        boolean seedCrates = overwriteBuiltIns || registry.getCrates().isEmpty();
        if (seedCrates) {
            for (CrateDefinition c : crates) {
                if (overwriteBuiltIns || registry.getCrate(c.id).isEmpty()) {
                    registry.putCrate(c);
                    saveCrateSync(c);
                    cCount++;
                }
            }
        }
        if (overwriteBuiltIns) {
            writePresetVersion(PRESET_VERSION);
            logger.info("Updated built-in MopoCrates presets (v" + PRESET_VERSION + "): "
                    + mCount + " models, " + eCount + " effects, " + aCount + " animations, " + cCount + " crates.");
        }
        return mCount + " models, " + eCount + " effects, " + aCount + " animations, " + cCount + " crates";
    }

    private int readPresetVersion() {
        if (!Files.exists(presetVersionFile)) return 0;
        try {
            return Integer.parseInt(Files.readString(presetVersionFile, StandardCharsets.UTF_8).trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private void writePresetVersion(int version) {
        AgentYaml.writeAtomic(presetVersionFile, String.valueOf(version));
    }

    private <T> void loadFolder(Path dir, Class<T> type, Consumer<T> consumer) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    String raw = Files.readString(p, StandardCharsets.UTF_8);
                    T obj = GSON.fromJson(raw, type);
                    if (obj != null) consumer.accept(obj);
                } catch (Exception e) {
                    logger.warning("Failed loading " + p.getFileName() + ": " + e.getMessage());
                }
            });
        } catch (IOException e) {
            logger.warning("Failed listing " + dir.getFileName() + ": " + e.getMessage());
        }
    }

    public void saveCrateAsync(CrateDefinition c) {
        String json = GSON.toJson(c);
        Path file = cratesDir.resolve(sanitize(c.id) + ".json");
        AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(file, json));
    }

    public void saveCrateSync(CrateDefinition c) {
        AgentYaml.writeAtomic(cratesDir.resolve(sanitize(c.id) + ".json"), GSON.toJson(c));
    }

    public void deleteCrateAsync(String id) {
        Path file = cratesDir.resolve(sanitize(id) + ".json");
        AgentYaml.executeIoAsync(() -> deleteQuietly(file));
    }

    public void saveModelAsync(CrateModelDef m) {
        String json = GSON.toJson(m);
        Path file = modelsDir.resolve(sanitize(m.id) + ".json");
        AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(file, json));
    }

    public void saveModelSync(CrateModelDef m) {
        AgentYaml.writeAtomic(modelsDir.resolve(sanitize(m.id) + ".json"), GSON.toJson(m));
    }

    public void deleteModelAsync(String id) {
        Path file = modelsDir.resolve(sanitize(id) + ".json");
        AgentYaml.executeIoAsync(() -> deleteQuietly(file));
    }

    public void saveEffectAsync(CrateEffectDef e) {
        String json = GSON.toJson(e);
        Path file = effectsDir.resolve(sanitize(e.id) + ".json");
        AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(file, json));
    }

    public void saveEffectSync(CrateEffectDef e) {
        AgentYaml.writeAtomic(effectsDir.resolve(sanitize(e.id) + ".json"), GSON.toJson(e));
    }

    public void deleteEffectAsync(String id) {
        Path file = effectsDir.resolve(sanitize(id) + ".json");
        AgentYaml.executeIoAsync(() -> deleteQuietly(file));
    }

    public void saveAnimationAsync(CrateAnimationDef a) {
        String json = GSON.toJson(a);
        Path file = animationsDir.resolve(sanitize(a.id) + ".json");
        AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(file, json));
    }

    public void saveAnimationSync(CrateAnimationDef a) {
        AgentYaml.writeAtomic(animationsDir.resolve(sanitize(a.id) + ".json"), GSON.toJson(a));
    }

    public void deleteAnimationAsync(String id) {
        Path file = animationsDir.resolve(sanitize(id) + ".json");
        AgentYaml.executeIoAsync(() -> deleteQuietly(file));
    }

    public void savePlacedCratesAsync(MopoCratesRegistry registry) {
        String json = GSON.toJson(new ArrayList<>(registry.getPlacedCrates()));
        AgentYaml.executeIoAsync(() -> AgentYaml.writeAtomic(placedFile, json));
    }

    public void savePlacedCratesSync(MopoCratesRegistry registry) {
        AgentYaml.writeAtomic(placedFile, GSON.toJson(new ArrayList<>(registry.getPlacedCrates())));
    }

    private void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
        }
    }

    public static String sanitize(String id) {
        if (id == null || id.isBlank()) return "unnamed";
        return id.trim().toLowerCase().replaceAll("[^a-z0-9_\\-]", "_");
    }
}
