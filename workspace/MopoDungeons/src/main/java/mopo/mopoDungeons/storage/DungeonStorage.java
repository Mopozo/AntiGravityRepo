package mopo.mopoDungeons.storage;

import agent.agentLib.yml.AgentYaml;
import mopo.mopoDungeons.model.CustomMobDefinition;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.model.LootEntry;
import mopo.mopoDungeons.model.LootPool;
import mopo.mopoDungeons.model.MobPool;
import mopo.mopoDungeons.model.MobPoolEntry;
import mopo.mopoDungeons.model.RoomEntry;
import mopo.mopoDungeons.model.RoomRole;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DungeonStorage {
    private static final List<String> DEFAULT_VANILLA_STRUCTURES = List.of(
            "minecraft:trial_chambers/chamber/chamber_1",
            "minecraft:trial_chambers/chamber/chamber_2",
            "minecraft:trial_chambers/chamber/chamber_4",
            "minecraft:trial_chambers/chamber/chamber_8",
            "minecraft:trial_chambers/chamber/assembly",
            "minecraft:trial_chambers/chamber/eruption",
            "minecraft:trial_chambers/chamber/pedestal",
            "minecraft:trial_chambers/hallway/straight",
            "minecraft:trial_chambers/hallway/left_corner",
            "minecraft:trial_chambers/hallway/right_corner",
            "minecraft:trial_chambers/hallway/encounter_1",
            "minecraft:trial_chambers/hallway/encounter_2",
            "minecraft:trial_chambers/hallway/encounter_3",
            "minecraft:trial_chambers/hallway/cache_1",
            "minecraft:trial_chambers/hallway/rubble",
            "minecraft:trial_chambers/intersection/intersection_1",
            "minecraft:trial_chambers/intersection/intersection_2",
            "minecraft:trial_chambers/corridor/entrance_1",
            "minecraft:trial_chambers/corridor/atrium_1"
    );

    private final JavaPlugin plugin;
    private final StructureRepository structureRepository;
    private final File dungeonsDir;
    private final File lootPoolsFile;
    private final File mobsFile;
    private final File mobPoolsFile;
    private final File structuresIndexFile;

    private final Map<String, DungeonDefinition> dungeons = new LinkedHashMap<>();
    private final Map<String, LootPool> lootPools = new LinkedHashMap<>();
    private final Map<String, CustomMobDefinition> customMobs = new LinkedHashMap<>();
    private final Map<String, MobPool> mobPools = new LinkedHashMap<>();

    public DungeonStorage(JavaPlugin plugin, StructureRepository structureRepository) {
        this.plugin = plugin;
        this.structureRepository = structureRepository;
        this.dungeonsDir = new File(plugin.getDataFolder(), "dungeons");
        this.lootPoolsFile = new File(plugin.getDataFolder(), "loot_pools.yml");
        this.mobsFile = new File(plugin.getDataFolder(), "mobs.yml");
        this.mobPoolsFile = new File(plugin.getDataFolder(), "mob_pools.yml");
        this.structuresIndexFile = new File(plugin.getDataFolder(), "structures_index.yml");
    }

    public void loadAll() {
        dungeons.clear();
        lootPools.clear();
        customMobs.clear();
        mobPools.clear();

        if (!dungeonsDir.exists()) dungeonsDir.mkdirs();

        loadStructuresIndex();
        loadLootPools();
        loadCustomMobs();
        loadMobPools();
        loadDungeons();

        // Seed vanilla presets on first run only (ZERO custom .nbt schematics)
        if (lootPools.isEmpty()) seedDefaultLootPools();
        if (customMobs.isEmpty()) seedDefaultMobs();
        if (mobPools.isEmpty()) seedDefaultMobPools();
        if (dungeons.isEmpty()) seedDefaultDungeons();
    }

    public void saveAllSync() {
        saveStructuresIndex(true);
        saveLootPools(true);
        saveCustomMobs(true);
        saveMobPools(true);
        for (DungeonDefinition d : dungeons.values()) {
            saveDungeon(d, true);
        }
    }

    // --- Structures Index ---
    private void loadStructuresIndex() {
        if (!structuresIndexFile.exists()) {
            structureRepository.setKnownVanillaKeys(DEFAULT_VANILLA_STRUCTURES);
            saveStructuresIndex(false);
            return;
        }
        AgentYaml yaml = AgentYaml.loadFromFile(structuresIndexFile, false);
        List<String> keys = yaml.getStringList("vanilla-structures");
        if (keys.isEmpty()) {
            structureRepository.setKnownVanillaKeys(DEFAULT_VANILLA_STRUCTURES);
            saveStructuresIndex(false);
        } else {
            structureRepository.setKnownVanillaKeys(keys);
        }
    }

    public void saveStructuresIndex(boolean sync) {
        AgentYaml yaml = new AgentYaml();
        yaml.set("vanilla-structures", new ArrayList<>(structureRepository.getKnownVanillaKeys()));
        saveYaml(yaml, structuresIndexFile, sync);
    }

    // --- Loot Pools ---
    private void loadLootPools() {
        if (!lootPoolsFile.exists()) return;
        AgentYaml yaml = AgentYaml.loadFromFile(lootPoolsFile, false);
        ConfigurationSection poolsSec = yaml.getConfigurationSection("pools");
        if (poolsSec == null) return;
        for (String id : poolsSec.getKeys(false)) {
            ConfigurationSection pSec = poolsSec.getConfigurationSection(id);
            if (pSec == null) continue;
            LootPool pool = new LootPool(
                    id.toLowerCase(Locale.ROOT),
                    pSec.getString("display-name", id),
                    pSec.getInt("min-rolls", 3),
                    pSec.getInt("max-rolls", 6),
                    pSec.getBoolean("vanilla-scatter", true),
                    pSec.getBoolean("split-stacks", true)
            );
            ConfigurationSection entriesSec = pSec.getConfigurationSection("entries");
            if (entriesSec != null) {
                for (String entryId : entriesSec.getKeys(false)) {
                    String path = "pools." + id + ".entries." + entryId;
                    ItemStack item = yaml.getSerializedItemStack(path + ".item");
                    if (item == null || item.getType().isAir()) continue;
                    pool.getEntries().add(new LootEntry(
                            entryId,
                            item,
                            yaml.getInt(path + ".min-amount", 1),
                            yaml.getInt(path + ".max-amount", 1),
                            yaml.getDouble(path + ".weight", 10.0),
                            yaml.getDouble(path + ".chance", 1.0)
                    ));
                }
            }
            lootPools.put(pool.getId(), pool);
        }
    }

    public void saveLootPools(boolean sync) {
        AgentYaml yaml = new AgentYaml();
        for (LootPool pool : lootPools.values()) {
            String base = "pools." + pool.getId();
            yaml.set(base + ".display-name", pool.getDisplayName());
            yaml.set(base + ".min-rolls", pool.getMinRolls());
            yaml.set(base + ".max-rolls", pool.getMaxRolls());
            yaml.set(base + ".vanilla-scatter", pool.isVanillaScatter());
            yaml.set(base + ".split-stacks", pool.isSplitStacks());
            for (LootEntry entry : pool.getEntries()) {
                String ep = base + ".entries." + entry.getId();
                yaml.setItemStack(ep + ".item", entry.getItem());
                yaml.set(ep + ".min-amount", entry.getMinAmount());
                yaml.set(ep + ".max-amount", entry.getMaxAmount());
                yaml.set(ep + ".weight", entry.getWeight());
                yaml.set(ep + ".chance", entry.getChance());
            }
        }
        saveYaml(yaml, lootPoolsFile, sync);
    }

    // --- Custom Mobs ---
    private void loadCustomMobs() {
        if (!mobsFile.exists()) return;
        AgentYaml yaml = AgentYaml.loadFromFile(mobsFile, false);
        ConfigurationSection mobsSec = yaml.getConfigurationSection("mobs");
        if (mobsSec == null) return;
        for (String id : mobsSec.getKeys(false)) {
            String base = "mobs." + id;
            EntityType type;
            try {
                type = EntityType.valueOf(yaml.getString(base + ".entity-type", "ZOMBIE").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                type = EntityType.ZOMBIE;
            }
            CustomMobDefinition mob = new CustomMobDefinition(
                    id.toLowerCase(Locale.ROOT),
                    yaml.getString(base + ".display-name", id),
                    type,
                    yaml.getDouble(base + ".max-health", 30.0),
                    yaml.getDouble(base + ".attack-damage", 5.0)
            );
            mob.setMovementSpeed(yaml.getDouble(base + ".movement-speed", 0.0));
            mob.setBoss(yaml.getBoolean(base + ".boss", false));
            mob.setGlowing(yaml.getBoolean(base + ".glowing", false));
            mob.setDropLootPoolId(yaml.getString(base + ".drop-loot-pool", ""));
            mob.setHelmet(yaml.getSerializedItemStack(base + ".equipment.helmet"));
            mob.setChestplate(yaml.getSerializedItemStack(base + ".equipment.chestplate"));
            mob.setLeggings(yaml.getSerializedItemStack(base + ".equipment.leggings"));
            mob.setBoots(yaml.getSerializedItemStack(base + ".equipment.boots"));
            mob.setMainHand(yaml.getSerializedItemStack(base + ".equipment.main-hand"));
            mob.setOffHand(yaml.getSerializedItemStack(base + ".equipment.off-hand"));
            customMobs.put(mob.getId(), mob);
        }
    }

    public void saveCustomMobs(boolean sync) {
        AgentYaml yaml = new AgentYaml();
        for (CustomMobDefinition mob : customMobs.values()) {
            String base = "mobs." + mob.getId();
            yaml.set(base + ".display-name", mob.getDisplayName());
            yaml.set(base + ".entity-type", mob.getEntityType().name());
            yaml.set(base + ".max-health", mob.getMaxHealth());
            yaml.set(base + ".attack-damage", mob.getAttackDamage());
            yaml.set(base + ".movement-speed", mob.getMovementSpeed());
            yaml.set(base + ".boss", mob.isBoss());
            yaml.set(base + ".glowing", mob.isGlowing());
            yaml.set(base + ".drop-loot-pool", mob.getDropLootPoolId());
            if (mob.getHelmet() != null) yaml.setItemStack(base + ".equipment.helmet", mob.getHelmet());
            if (mob.getChestplate() != null) yaml.setItemStack(base + ".equipment.chestplate", mob.getChestplate());
            if (mob.getLeggings() != null) yaml.setItemStack(base + ".equipment.leggings", mob.getLeggings());
            if (mob.getBoots() != null) yaml.setItemStack(base + ".equipment.boots", mob.getBoots());
            if (mob.getMainHand() != null) yaml.setItemStack(base + ".equipment.main-hand", mob.getMainHand());
            if (mob.getOffHand() != null) yaml.setItemStack(base + ".equipment.off-hand", mob.getOffHand());
        }
        saveYaml(yaml, mobsFile, sync);
    }

    // --- Mob Pools ---
    private void loadMobPools() {
        if (!mobPoolsFile.exists()) return;
        AgentYaml yaml = AgentYaml.loadFromFile(mobPoolsFile, false);
        ConfigurationSection poolsSec = yaml.getConfigurationSection("pools");
        if (poolsSec == null) return;
        for (String id : poolsSec.getKeys(false)) {
            ConfigurationSection pSec = poolsSec.getConfigurationSection(id);
            if (pSec == null) continue;
            MobPool pool = new MobPool(id.toLowerCase(Locale.ROOT), pSec.getString("display-name", id));
            List<Map<?, ?>> list = pSec.getMapList("entries");
            for (Map<?, ?> map : list) {
                Object mobIdObj = map.get("mob-id");
                if (mobIdObj == null) continue;
                String mobId = mobIdObj.toString().toLowerCase(Locale.ROOT);
                double weight = map.get("weight") instanceof Number n ? n.doubleValue() : 10.0;
                int minC = map.get("min-count") instanceof Number n ? n.intValue() : 1;
                int maxC = map.get("max-count") instanceof Number n ? n.intValue() : minC;
                pool.getEntries().add(new MobPoolEntry(mobId, weight, minC, maxC));
            }
            mobPools.put(pool.getId(), pool);
        }
    }

    public void saveMobPools(boolean sync) {
        AgentYaml yaml = new AgentYaml();
        for (MobPool pool : mobPools.values()) {
            String base = "pools." + pool.getId();
            yaml.set(base + ".display-name", pool.getDisplayName());
            List<Map<String, Object>> list = new ArrayList<>();
            for (MobPoolEntry entry : pool.getEntries()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("mob-id", entry.getMobId());
                map.put("weight", entry.getWeight());
                map.put("min-count", entry.getMinCount());
                map.put("max-count", entry.getMaxCount());
                list.add(map);
            }
            yaml.set(base + ".entries", list);
        }
        saveYaml(yaml, mobPoolsFile, sync);
    }

    // --- Dungeons ---
    private void loadDungeons() {
        File[] files = dungeonsDir.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return;
        for (File file : files) {
            AgentYaml yaml = AgentYaml.loadFromFile(file, false);
            String id = yaml.getString("id", file.getName().substring(0, file.getName().length() - 4)).toLowerCase(Locale.ROOT);
            DungeonDefinition dungeon = new DungeonDefinition(id, yaml.getString("display-name", id));
            dungeon.setDescription(yaml.getStringList("description"));
            dungeon.setIcon(matchMaterial(yaml.getString("icon"), Material.SPAWNER));
            dungeon.setEnabled(yaml.getBoolean("enabled", true));

            ConfigurationSection floorsSec = yaml.getConfigurationSection("floors");
            if (floorsSec != null) {
                for (String floorId : floorsSec.getKeys(false)) {
                    ConfigurationSection fs = floorsSec.getConfigurationSection(floorId);
                    if (fs == null) continue;
                    FloorDefinition floor = new FloorDefinition(
                            floorId.toLowerCase(Locale.ROOT),
                            fs.getString("display-name", floorId),
                            fs.getInt("floor-number", dungeon.getFloors().size() + 1)
                    );
                    floor.setIcon(matchMaterial(fs.getString("icon"), Material.IRON_DOOR));
                    floor.setMinRooms(fs.getInt("min-rooms", 6));
                    floor.setMaxRooms(fs.getInt("max-rooms", 10));
                    floor.setMaxDepth(fs.getInt("max-depth", 5));
                    floor.setMaxPartySize(fs.getInt("max-party-size", 5));
                    floor.setTimeLimitSeconds(fs.getInt("time-limit-seconds", 600));
                    floor.setDefaultLootPoolId(fs.getString("default-loot-pool", ""));
                    floor.setDefaultMobPoolId(fs.getString("default-mob-pool", ""));
                    floor.setBossMobId(fs.getString("boss-mob-id", ""));
                    floor.setMobSpawnChance(fs.getDouble("mob-spawn-chance", 0.8));
                    floor.setMobHealthMultiplier(fs.getDouble("mob-health-multiplier", 1.0));
                    floor.setMobDamageMultiplier(fs.getDouble("mob-damage-multiplier", 1.0));
                    floor.setSealBlock(matchMaterial(fs.getString("seal-block"), Material.TUFF_BRICKS));
                    floor.setCompletionCommands(new ArrayList<>(fs.getStringList("completion-commands")));

                    List<Map<?, ?>> roomsList = fs.getMapList("rooms");
                    for (Map<?, ?> rm : roomsList) {
                        Object keyObj = rm.get("structure");
                        if (keyObj == null) continue;
                        String key = keyObj.toString();
                        String dName = rm.get("display-name") != null ? rm.get("display-name").toString() : null;
                        RoomRole role = RoomRole.fromString(rm.get("role") != null ? rm.get("role").toString() : "NORMAL", RoomRole.NORMAL);
                        double weight = rm.get("weight") instanceof Number n ? n.doubleValue() : 10.0;
                        int minCount = rm.get("min-count") instanceof Number n ? n.intValue() : 0;
                        int maxCount = rm.get("max-count") instanceof Number n ? n.intValue() : -1;
                        boolean allowRot = !(rm.get("allow-rotation") instanceof Boolean b) || b;
                        Material marker = rm.get("custom-mob-marker-block") != null
                                ? matchMaterial(rm.get("custom-mob-marker-block").toString(), null) : null;
                        String customLoot = rm.get("custom-loot-pool") != null ? rm.get("custom-loot-pool").toString() : null;
                        String customMob = rm.get("custom-mob-pool") != null ? rm.get("custom-mob-pool").toString() : null;
                        floor.getRoomPool().add(new RoomEntry(key, dName, role, weight, minCount, maxCount, allowRot, marker, customLoot, customMob));
                    }
                    dungeon.addFloor(floor);
                }
            }
            dungeons.put(dungeon.getId(), dungeon);
        }
    }

    public void saveDungeon(DungeonDefinition dungeon, boolean sync) {
        AgentYaml yaml = new AgentYaml();
        yaml.set("id", dungeon.getId());
        yaml.set("display-name", dungeon.getDisplayName());
        yaml.set("description", dungeon.getDescription());
        yaml.set("icon", dungeon.getIcon().name());
        yaml.set("enabled", dungeon.isEnabled());

        for (FloorDefinition floor : dungeon.getFloors().values()) {
            String base = "floors." + floor.getId();
            yaml.set(base + ".display-name", floor.getDisplayName());
            yaml.set(base + ".floor-number", floor.getFloorNumber());
            yaml.set(base + ".icon", floor.getIcon().name());
            yaml.set(base + ".min-rooms", floor.getMinRooms());
            yaml.set(base + ".max-rooms", floor.getMaxRooms());
            yaml.set(base + ".max-depth", floor.getMaxDepth());
            yaml.set(base + ".max-party-size", floor.getMaxPartySize());
            yaml.set(base + ".time-limit-seconds", floor.getTimeLimitSeconds());
            yaml.set(base + ".default-loot-pool", floor.getDefaultLootPoolId());
            yaml.set(base + ".default-mob-pool", floor.getDefaultMobPoolId());
            yaml.set(base + ".boss-mob-id", floor.getBossMobId());
            yaml.set(base + ".mob-spawn-chance", floor.getMobSpawnChance());
            yaml.set(base + ".mob-health-multiplier", floor.getMobHealthMultiplier());
            yaml.set(base + ".mob-damage-multiplier", floor.getMobDamageMultiplier());
            yaml.set(base + ".seal-block", floor.getSealBlock().name());
            yaml.set(base + ".completion-commands", floor.getCompletionCommands());

            List<Map<String, Object>> roomsList = new ArrayList<>();
            for (RoomEntry room : floor.getRoomPool()) {
                Map<String, Object> rm = new LinkedHashMap<>();
                rm.put("structure", room.getStructureKey());
                rm.put("display-name", room.getDisplayName());
                rm.put("role", room.getRole().name());
                rm.put("weight", room.getWeight());
                rm.put("min-count", room.getMinCount());
                rm.put("max-count", room.getMaxCount());
                rm.put("allow-rotation", room.isAllowRotation());
                if (room.getCustomMobMarkerBlock() != null) rm.put("custom-mob-marker-block", room.getCustomMobMarkerBlock().name());
                if (room.getCustomLootPoolId() != null) rm.put("custom-loot-pool", room.getCustomLootPoolId());
                if (room.getCustomMobPoolId() != null) rm.put("custom-mob-pool", room.getCustomMobPoolId());
                roomsList.add(rm);
            }
            yaml.set(base + ".rooms", roomsList);
        }

        File file = new File(dungeonsDir, dungeon.getId() + ".yml");
        saveYaml(yaml, file, sync);
    }

    public boolean deleteDungeon(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (dungeons.remove(key) == null) return false;
        File file = new File(dungeonsDir, key + ".yml");
        return !file.exists() || file.delete();
    }

    // --- Default Vanilla Presets (NO custom .nbt files) ---
    private void seedDefaultLootPools() {
        LootPool f1 = new LootPool("trial_floor_1", "<yellow>Trial Floor I Loot", 4, 7, true, true);
        f1.getEntries().add(new LootEntry("iron_ingot", new ItemStack(Material.IRON_INGOT), 2, 8, 25, 1.0));
        f1.getEntries().add(new LootEntry("gold_ingot", new ItemStack(Material.GOLD_INGOT), 2, 6, 18, 1.0));
        f1.getEntries().add(new LootEntry("copper_ingot", new ItemStack(Material.COPPER_INGOT), 4, 12, 22, 1.0));
        f1.getEntries().add(new LootEntry("cooked_beef", new ItemStack(Material.COOKED_BEEF), 2, 6, 20, 1.0));
        f1.getEntries().add(new LootEntry("arrow", new ItemStack(Material.ARROW), 6, 16, 18, 1.0));
        f1.getEntries().add(new LootEntry("golden_apple", new ItemStack(Material.GOLDEN_APPLE), 1, 2, 8, 0.75));
        f1.getEntries().add(new LootEntry("emerald", new ItemStack(Material.EMERALD), 1, 5, 14, 0.9));
        f1.getEntries().add(new LootEntry("diamond", new ItemStack(Material.DIAMOND), 1, 2, 5, 0.55));
        f1.getEntries().add(new LootEntry("iron_sword", new ItemStack(Material.IRON_SWORD), 1, 1, 6, 0.8));
        lootPools.put(f1.getId(), f1);

        LootPool f2 = new LootPool("trial_floor_2", "<red>Trial Floor II Loot", 5, 9, true, true);
        f2.getEntries().add(new LootEntry("diamond", new ItemStack(Material.DIAMOND), 1, 4, 16, 0.9));
        f2.getEntries().add(new LootEntry("emerald", new ItemStack(Material.EMERALD), 3, 9, 20, 1.0));
        f2.getEntries().add(new LootEntry("golden_apple", new ItemStack(Material.GOLDEN_APPLE), 1, 3, 14, 0.85));
        f2.getEntries().add(new LootEntry("wind_charge", new ItemStack(Material.WIND_CHARGE), 4, 12, 18, 1.0));
        f2.getEntries().add(new LootEntry("trial_key", new ItemStack(Material.TRIAL_KEY), 1, 1, 6, 0.6));
        f2.getEntries().add(new LootEntry("enchanted_golden_apple", new ItemStack(Material.ENCHANTED_GOLDEN_APPLE), 1, 1, 2, 0.35));
        f2.getEntries().add(new LootEntry("diamond_sword", new ItemStack(Material.DIAMOND_SWORD), 1, 1, 4, 0.5));
        f2.getEntries().add(new LootEntry("experience_bottle", new ItemStack(Material.EXPERIENCE_BOTTLE), 3, 10, 18, 1.0));
        lootPools.put(f2.getId(), f2);
        saveLootPools(false);
    }

    private void seedDefaultMobs() {
        CustomMobDefinition zombie = new CustomMobDefinition("crypt_zombie", "<green>Crypt Zombie", EntityType.ZOMBIE, 30, 5);
        zombie.setHelmet(new ItemStack(Material.CHAINMAIL_HELMET));
        zombie.setMainHand(new ItemStack(Material.IRON_SWORD));
        customMobs.put(zombie.getId(), zombie);

        CustomMobDefinition skel = new CustomMobDefinition("trial_skeleton", "<gray>Trial Marksman", EntityType.SKELETON, 26, 4);
        skel.setHelmet(new ItemStack(Material.IRON_HELMET));
        skel.setMainHand(new ItemStack(Material.BOW));
        customMobs.put(skel.getId(), skel);

        CustomMobDefinition husk = new CustomMobDefinition("copper_husk", "<gold>Copper Husk", EntityType.HUSK, 42, 7);
        husk.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
        husk.setMainHand(new ItemStack(Material.IRON_AXE));
        customMobs.put(husk.getId(), husk);

        CustomMobDefinition breezeBoss = new CustomMobDefinition("breeze_warden", "<aqua><bold>Breeze Warden", EntityType.BREEZE, 140, 10);
        breezeBoss.setBoss(true);
        breezeBoss.setGlowing(true);
        breezeBoss.setDropLootPoolId("trial_floor_1");
        customMobs.put(breezeBoss.getId(), breezeBoss);

        CustomMobDefinition knightBoss = new CustomMobDefinition("catacomb_knight", "<red><bold>Catacomb Knight", EntityType.WITHER_SKELETON, 220, 13);
        knightBoss.setBoss(true);
        knightBoss.setGlowing(true);
        knightBoss.setHelmet(new ItemStack(Material.NETHERITE_HELMET));
        knightBoss.setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE));
        knightBoss.setMainHand(new ItemStack(Material.DIAMOND_SWORD));
        knightBoss.setDropLootPoolId("trial_floor_2");
        customMobs.put(knightBoss.getId(), knightBoss);
        saveCustomMobs(false);
    }

    private void seedDefaultMobPools() {
        MobPool p1 = new MobPool("floor_1_mobs", "<yellow>Floor I Mobs");
        p1.getEntries().add(new MobPoolEntry("crypt_zombie", 20, 1, 2));
        p1.getEntries().add(new MobPoolEntry("trial_skeleton", 14, 1, 2));
        p1.getEntries().add(new MobPoolEntry("copper_husk", 8, 1, 1));
        mobPools.put(p1.getId(), p1);

        MobPool p2 = new MobPool("floor_2_mobs", "<red>Floor II Mobs");
        p2.getEntries().add(new MobPoolEntry("crypt_zombie", 14, 1, 3));
        p2.getEntries().add(new MobPoolEntry("trial_skeleton", 16, 1, 2));
        p2.getEntries().add(new MobPoolEntry("copper_husk", 16, 1, 2));
        mobPools.put(p2.getId(), p2);
        saveMobPools(false);
    }

    private void seedDefaultDungeons() {
        DungeonDefinition trial = new DungeonDefinition("trial_catacombs", "<gold><bold>Trial Catacombs");
        trial.setIcon(Material.TRIAL_KEY);
        trial.setDescription(List.of(
                "<gray>Procedurally connected vanilla Trial Chambers.",
                "<gray>Explore rooms, loot scattered chests, defeat the boss!"
        ));

        FloorDefinition f1 = new FloorDefinition("floor_1", "<yellow>Floor I - Copper Corridors", 1);
        f1.setIcon(Material.COPPER_BLOCK);
        f1.setMinRooms(6);
        f1.setMaxRooms(10);
        f1.setMaxDepth(5);
        f1.setDefaultLootPoolId("trial_floor_1");
        f1.setDefaultMobPoolId("floor_1_mobs");
        f1.setBossMobId("breeze_warden");
        f1.setMobSpawnChance(0.85);
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/chamber_1", "Entrance Chamber", RoomRole.START, 10));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/straight", "Straight Hallway", RoomRole.CORRIDOR, 18));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/left_corner", "Left Corner", RoomRole.CORRIDOR, 14));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/right_corner", "Right Corner", RoomRole.CORRIDOR, 14));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/encounter_1", "Encounter I", RoomRole.NORMAL, 16));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/encounter_2", "Encounter II", RoomRole.NORMAL, 14));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/chamber_2", "Copper Arena", RoomRole.NORMAL, 8));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/cache_1", "Supply Cache", RoomRole.LOOT, 12));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/rubble", "Rubble Cap", RoomRole.DEAD_END, 10));
        f1.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/chamber_8", "Boss Vault", RoomRole.BOSS, 10));
        trial.addFloor(f1);

        FloorDefinition f2 = new FloorDefinition("floor_2", "<red>Floor II - Trial Sanctum", 2);
        f2.setIcon(Material.OMINOUS_TRIAL_KEY);
        f2.setMinRooms(9);
        f2.setMaxRooms(14);
        f2.setMaxDepth(6);
        f2.setMobHealthMultiplier(1.5);
        f2.setMobDamageMultiplier(1.35);
        f2.setDefaultLootPoolId("trial_floor_2");
        f2.setDefaultMobPoolId("floor_2_mobs");
        f2.setBossMobId("catacomb_knight");
        f2.setMobSpawnChance(0.95);
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/chamber_1", "Sanctum Gate", RoomRole.START, 10));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/straight", "Straight Hallway", RoomRole.CORRIDOR, 15));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/left_corner", "Left Corner", RoomRole.CORRIDOR, 12));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/right_corner", "Right Corner", RoomRole.CORRIDOR, 12));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/encounter_1", "Encounter I", RoomRole.NORMAL, 14));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/encounter_2", "Encounter II", RoomRole.NORMAL, 14));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/encounter_3", "Vertical Encounter", RoomRole.NORMAL, 12));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/chamber_4", "Trial Hall", RoomRole.NORMAL, 10));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/chamber_8", "Grand Vault", RoomRole.NORMAL, 8));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/cache_1", "Treasure Cache", RoomRole.LOOT, 12));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/hallway/rubble", "Rubble Cap", RoomRole.DEAD_END, 10));
        f2.getRoomPool().add(new RoomEntry("minecraft:trial_chambers/chamber/assembly", "Sanctum Boss Arena", RoomRole.BOSS, 10));
        trial.addFloor(f2);

        dungeons.put(trial.getId(), trial);
        saveDungeon(trial, false);
    }

    private void saveYaml(AgentYaml yaml, File file, boolean sync) {
        if (sync) {
            yaml.saveSync(file);
        } else {
            yaml.saveAsync(file);
        }
    }

    private static Material matchMaterial(String name, Material fallback) {
        if (name == null || name.isBlank()) return fallback;
        Material m = Material.matchMaterial(name.trim().toUpperCase(Locale.ROOT));
        return m != null ? m : fallback;
    }

    // --- Accessors ---
    public Map<String, DungeonDefinition> getDungeonsMap() { return dungeons; }
    public Collection<DungeonDefinition> getDungeons() { return Collections.unmodifiableCollection(dungeons.values()); }
    public DungeonDefinition getDungeon(String id) { return id == null ? null : dungeons.get(id.toLowerCase(Locale.ROOT)); }

    public Map<String, LootPool> getLootPoolsMap() { return lootPools; }
    public Collection<LootPool> getLootPools() { return Collections.unmodifiableCollection(lootPools.values()); }
    public LootPool getLootPool(String id) { return id == null || id.isBlank() ? null : lootPools.get(id.toLowerCase(Locale.ROOT)); }

    public Map<String, CustomMobDefinition> getCustomMobsMap() { return customMobs; }
    public Collection<CustomMobDefinition> getCustomMobs() { return Collections.unmodifiableCollection(customMobs.values()); }
    public CustomMobDefinition getCustomMob(String id) { return id == null || id.isBlank() ? null : customMobs.get(id.toLowerCase(Locale.ROOT)); }

    public Map<String, MobPool> getMobPoolsMap() { return mobPools; }
    public Collection<MobPool> getMobPools() { return Collections.unmodifiableCollection(mobPools.values()); }
    public MobPool getMobPool(String id) { return id == null || id.isBlank() ? null : mobPools.get(id.toLowerCase(Locale.ROOT)); }
}
