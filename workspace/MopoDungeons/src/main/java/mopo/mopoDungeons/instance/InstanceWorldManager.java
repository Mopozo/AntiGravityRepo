package mopo.mopoDungeons.instance;

import mopo.mopoDungeons.generation.DungeonLayout;
import mopo.mopoDungeons.model.BoundingBoxInt;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BlockVector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;

public class InstanceWorldManager {
    private final JavaPlugin plugin;
    private final String worldName;
    private final int plotSpacing;
    private final AtomicInteger plotCounter = new AtomicInteger(0);
    private World instanceWorld;

    public InstanceWorldManager(JavaPlugin plugin, String worldName, int plotSpacing) {
        this.plugin = plugin;
        this.worldName = worldName;
        this.plotSpacing = Math.max(128, plotSpacing);
    }

    public World getOrCreateWorld() {
        if (instanceWorld != null && Bukkit.getWorld(worldName) != null) {
            return instanceWorld;
        }
        World existing = Bukkit.getWorld(worldName);
        if (existing != null) {
            instanceWorld = existing;
            configureRules(existing);
            return existing;
        }
        WorldCreator creator = new WorldCreator(worldName)
                .generator(new VoidChunkGenerator())
                .generateStructures(false);
        instanceWorld = creator.createWorld();
        if (instanceWorld != null) {
            configureRules(instanceWorld);
            plugin.getLogger().info("Loaded dedicated void dungeon world: " + worldName);
        }
        return instanceWorld;
    }

    private void configureRules(World world) {
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.MOB_GRIEFING, false);
        world.setGameRule(GameRules.PVP, false);
        world.setTime(6000L);
        world.setAutoSave(false);
    }

    public String getWorldName() { return worldName; }
    public int getPlotSpacing() { return plotSpacing; }
    public int getMaxHalfExtent() { return Math.max(48, (plotSpacing / 2) - 24); }

    public BlockVector allocatePlotCenter() {
        int idx = plotCounter.getAndIncrement();
        int row = (int) Math.sqrt(idx);
        int col = idx - row * row;
        int gx = row + 1;
        int gz = col + 1;
        return new BlockVector(gx * plotSpacing, 64, gz * plotSpacing);
    }

    public boolean isInstanceWorld(World world) {
        return world != null && world.getName().equalsIgnoreCase(worldName);
    }

    public void cleanupPlotAsync(DungeonLayout layout, Runnable onDone) {
        World world = getOrCreateWorld();
        if (world == null || layout == null) {
            if (onDone != null) onDone.run();
            return;
        }

        // 1. Remove non-player entities in placed rooms
        removeEntitiesInLayout(world, layout);

        // 2. Build queue of room bounding boxes to clear in slices (keeps TPS high)
        Deque<int[]> cursorQueue = new ArrayDeque<>();
        for (DungeonLayout.PlacedRoom room : layout.getRooms()) {
            BoundingBoxInt b = room.getBounds();
            cursorQueue.add(new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ(), b.minX(), b.minY(), b.minZ()});
        }

        if (cursorQueue.isEmpty()) {
            if (onDone != null) onDone.run();
            return;
        }

        final int budgetPerTick = 4096;
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int cleared = 0;
            while (!cursorQueue.isEmpty() && cleared < budgetPerTick) {
                int[] box = cursorQueue.peek();
                int minX = box[0], minY = box[1], minZ = box[2];
                int maxX = box[3], maxY = box[4], maxZ = box[5];
                int x = box[6], y = box[7], z = box[8];

                while (y <= maxY && cleared < budgetPerTick) {
                    while (z <= maxZ && cleared < budgetPerTick) {
                        while (x <= maxX && cleared < budgetPerTick) {
                            var block = world.getBlockAt(x, y, z);
                            if (!block.getType().isAir()) {
                                block.setType(Material.AIR, false);
                            }
                            cleared++;
                            x++;
                        }
                        if (x > maxX) { x = minX; z++; }
                    }
                    if (z > maxZ) { z = minZ; y++; }
                }
                if (y > maxY) {
                    cursorQueue.poll();
                } else {
                    box[6] = x; box[7] = y; box[8] = z;
                }
            }
            if (cursorQueue.isEmpty()) {
                task.cancel();
                if (onDone != null) onDone.run();
            }
        }, 1L, 1L);
    }

    public void cleanupPlotSync(DungeonLayout layout) {
        World world = Bukkit.getWorld(worldName);
        if (world == null || layout == null) return;
        removeEntitiesInLayout(world, layout);
        for (DungeonLayout.PlacedRoom room : layout.getRooms()) {
            BoundingBoxInt b = room.getBounds();
            for (int y = b.minY(); y <= b.maxY(); y++) {
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    for (int x = b.minX(); x <= b.maxX(); x++) {
                        var block = world.getBlockAt(x, y, z);
                        if (!block.getType().isAir()) {
                            block.setType(Material.AIR, false);
                        }
                    }
                }
            }
        }
    }

    private void removeEntitiesInLayout(World world, DungeonLayout layout) {
        if (layout.getRooms().isEmpty()) return;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (DungeonLayout.PlacedRoom room : layout.getRooms()) {
            BoundingBoxInt b = room.getBounds().expand(4);
            minX = Math.min(minX, b.minX()); minY = Math.min(minY, b.minY()); minZ = Math.min(minZ, b.minZ());
            maxX = Math.max(maxX, b.maxX()); maxY = Math.max(maxY, b.maxY()); maxZ = Math.max(maxZ, b.maxZ());
        }
        BoundingBoxInt total = new BoundingBoxInt(minX, minY, minZ, maxX, maxY, maxZ);
        for (Entity entity : world.getEntities()) {
            if (entity instanceof Player) continue;
            if (total.contains(entity.getLocation().getBlockX(), entity.getLocation().getBlockY(), entity.getLocation().getBlockZ())) {
                entity.remove();
            }
        }
    }
}
