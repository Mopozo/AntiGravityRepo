package mopo.mopoDungeons.storage;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class ConfigManager {
    private final JavaPlugin plugin;

    private String instanceWorldName = "mopodungeons_instances";
    private int plotSpacing = 512;
    private int maxStructureDimension = 48;
    private boolean protectDungeonBlocks = true;
    private boolean keepInventoryInDungeon = true;
    private int completionDelaySeconds = 15;
    private int roomsPlacedPerTick = 2;

    private List<String> doorJigsawTags = List.of("mopodungeons:door", "minecraft:in_connector", "minecraft:entrance");
    private List<String> mobJigsawTags = List.of("mopodungeons:mob_spawn", "mopodungeons:mob:*", "minecraft:spawner_connector");
    private List<String> bossJigsawTags = List.of("mopodungeons:boss_spawn", "mopodungeons:boss");
    private List<String> lootJigsawTags = List.of("mopodungeons:loot", "mopodungeons:loot_barrel", "minecraft:reward_connector", "minecraft:chest_connector");
    private List<String> spawnJigsawTags = List.of("mopodungeons:player_spawn", "mopodungeons:start");

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration c = plugin.getConfig();

        instanceWorldName = c.getString("instance-world", "mopodungeons_instances");
        plotSpacing = Math.max(128, c.getInt("plot-spacing", 512));
        maxStructureDimension = Math.max(8, c.getInt("max-structure-dimension", 48));

        protectDungeonBlocks = c.getBoolean("gameplay.protect-dungeon-blocks", true);
        keepInventoryInDungeon = c.getBoolean("gameplay.keep-inventory-in-dungeon", true);
        completionDelaySeconds = Math.max(3, c.getInt("gameplay.completion-delay-seconds", 15));
        roomsPlacedPerTick = Math.max(1, c.getInt("gameplay.rooms-placed-per-tick", 2));

        List<String> doors = c.getStringList("jigsaw-tags.door");
        if (!doors.isEmpty()) doorJigsawTags = List.copyOf(doors);
        List<String> mobs = c.getStringList("jigsaw-tags.mob");
        if (!mobs.isEmpty()) mobJigsawTags = List.copyOf(mobs);
        List<String> bosses = c.getStringList("jigsaw-tags.boss");
        if (!bosses.isEmpty()) bossJigsawTags = List.copyOf(bosses);
        List<String> loot = c.getStringList("jigsaw-tags.loot");
        if (!loot.isEmpty()) lootJigsawTags = List.copyOf(loot);
        List<String> spawn = c.getStringList("jigsaw-tags.player-spawn");
        if (!spawn.isEmpty()) spawnJigsawTags = List.copyOf(spawn);
    }

    public String getInstanceWorldName() { return instanceWorldName; }
    public int getPlotSpacing() { return plotSpacing; }
    public int getMaxStructureDimension() { return maxStructureDimension; }
    public boolean isProtectDungeonBlocks() { return protectDungeonBlocks; }
    public boolean isKeepInventoryInDungeon() { return keepInventoryInDungeon; }
    public int getCompletionDelaySeconds() { return completionDelaySeconds; }
    public int getRoomsPlacedPerTick() { return roomsPlacedPerTick; }

    public List<String> getDoorJigsawTags() { return doorJigsawTags; }
    public List<String> getMobJigsawTags() { return mobJigsawTags; }
    public List<String> getBossJigsawTags() { return bossJigsawTags; }
    public List<String> getLootJigsawTags() { return lootJigsawTags; }
    public List<String> getSpawnJigsawTags() { return spawnJigsawTags; }
}
