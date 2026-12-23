package mopo.mopoDungeons.instance;

import mopo.mopoDungeons.generation.DungeonLayout;
import mopo.mopoDungeons.model.DungeonDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.util.BlockVector;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DungeonRun {
    private final UUID runId = UUID.randomUUID();
    private final DungeonDefinition dungeon;
    private final FloorDefinition floor;
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Map<UUID, Location> returnLocations = new HashMap<>();
    private final Set<BlockVector> openedChests = new HashSet<>();
    private final long startTimeMillis = System.currentTimeMillis();
    private final BossBar bossBar;

    private DungeonLayout layout;
    private Location spawnLocation;
    private int totalMobs;
    private int killedMobs;
    private int totalChests;
    private boolean bossSpawned;
    private boolean bossDefeated;
    private boolean ready;
    private boolean completed;
    private boolean ending;
    private boolean cancelled;
    private int endCountdownSeconds = -1;

    public DungeonRun(DungeonDefinition dungeon, FloorDefinition floor, BossBar bossBar) {
        this.dungeon = dungeon;
        this.floor = floor;
        this.bossBar = bossBar;
    }

    public UUID getRunId() { return runId; }
    public DungeonDefinition getDungeon() { return dungeon; }
    public FloorDefinition getFloor() { return floor; }
    public Set<UUID> getPlayers() { return Collections.unmodifiableSet(players); }
    public void addPlayer(UUID playerId, Location returnLoc) {
        players.add(playerId);
        if (returnLoc != null) returnLocations.put(playerId, returnLoc.clone());
    }
    public Location removePlayer(UUID playerId) {
        players.remove(playerId);
        return returnLocations.remove(playerId);
    }
    public Location getReturnLocation(UUID playerId) { return returnLocations.get(playerId); }

    public BossBar getBossBar() { return bossBar; }
    public void setBossBarName(Component component) { bossBar.name(component); }

    public DungeonLayout getLayout() { return layout; }
    public void setLayout(DungeonLayout layout) { this.layout = layout; }

    public Location getSpawnLocation() { return spawnLocation; }
    public void setSpawnLocation(Location spawnLocation) { this.spawnLocation = spawnLocation; }

    public int getTotalMobs() { return totalMobs; }
    public void incrementTotalMobs() { totalMobs++; }

    public int getKilledMobs() { return killedMobs; }
    public void incrementKilledMobs() { killedMobs++; }

    public int getTotalChests() { return totalChests; }
    public void incrementTotalChests() { totalChests++; }

    public boolean markChestOpened(BlockVector pos) { return openedChests.add(pos); }
    public int getOpenedChestCount() { return openedChests.size(); }

    public boolean isBossSpawned() { return bossSpawned; }
    public void setBossSpawned(boolean bossSpawned) { this.bossSpawned = bossSpawned; }

    public boolean isBossDefeated() { return bossDefeated; }
    public void setBossDefeated(boolean bossDefeated) { this.bossDefeated = bossDefeated; }

    public boolean isReady() { return ready; }
    public void setReady(boolean ready) { this.ready = ready; }

    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }

    public boolean isEnding() { return ending; }
    public void setEnding(boolean ending) { this.ending = ending; }

    public boolean isCancelled() { return cancelled; }
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    public int getEndCountdownSeconds() { return endCountdownSeconds; }
    public void setEndCountdownSeconds(int endCountdownSeconds) { this.endCountdownSeconds = endCountdownSeconds; }

    public long getElapsedSeconds() {
        return Math.max(0L, (System.currentTimeMillis() - startTimeMillis) / 1000L);
    }

    public long getRemainingSeconds() {
        return Math.max(0L, floor.getTimeLimitSeconds() - getElapsedSeconds());
    }
}
