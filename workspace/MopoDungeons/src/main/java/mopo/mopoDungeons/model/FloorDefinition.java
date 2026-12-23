package mopo.mopoDungeons.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class FloorDefinition {
    private final String id;
    private String displayName;
    private int floorNumber;
    private Material icon;
    private int minRooms;
    private int maxRooms;
    private int maxDepth;
    private int maxPartySize;
    private int timeLimitSeconds;
    private String defaultLootPoolId;
    private String defaultMobPoolId;
    private String bossMobId;
    private double mobSpawnChance;
    private double mobHealthMultiplier;
    private double mobDamageMultiplier;
    private Material sealBlock;
    private List<String> completionCommands;
    private List<RoomEntry> roomPool;

    public FloorDefinition(String id, String displayName, int floorNumber) {
        this.id = id;
        this.displayName = displayName != null ? displayName : id;
        this.floorNumber = floorNumber;
        this.icon = Material.IRON_DOOR;
        this.minRooms = 6;
        this.maxRooms = 10;
        this.maxDepth = 5;
        this.maxPartySize = 5;
        this.timeLimitSeconds = 600;
        this.defaultLootPoolId = "";
        this.defaultMobPoolId = "";
        this.bossMobId = "";
        this.mobSpawnChance = 0.8;
        this.mobHealthMultiplier = 1.0;
        this.mobDamageMultiplier = 1.0;
        this.sealBlock = Material.TUFF_BRICKS;
        this.completionCommands = new ArrayList<>();
        this.roomPool = new ArrayList<>();
    }

    public double getTotalWeight(Set<RoomRole> roles) {
        double total = 0.0;
        for (RoomEntry entry : roomPool) {
            if (roles == null || roles.isEmpty() || roles.contains(entry.getRole())) {
                total += entry.getWeight();
            }
        }
        return total;
    }

    public double getTotalWeightForRole(RoomRole role) {
        double total = 0.0;
        for (RoomEntry entry : roomPool) {
            if (entry.getRole() == role) {
                total += entry.getWeight();
            }
        }
        return total;
    }

    public double getSpawnChancePercent(RoomEntry entry) {
        double total = getTotalWeightForRole(entry.getRole());
        if (total <= 0.0) return 0.0;
        return (entry.getWeight() / total) * 100.0;
    }

    public String getId() { return id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public int getFloorNumber() { return floorNumber; }
    public void setFloorNumber(int floorNumber) { this.floorNumber = Math.max(1, floorNumber); }

    public Material getIcon() { return icon; }
    public void setIcon(Material icon) { this.icon = icon != null && icon.isItem() ? icon : Material.IRON_DOOR; }

    public int getMinRooms() { return minRooms; }
    public void setMinRooms(int minRooms) {
        this.minRooms = Math.max(2, minRooms);
        if (this.maxRooms < this.minRooms) this.maxRooms = this.minRooms;
    }

    public int getMaxRooms() { return maxRooms; }
    public void setMaxRooms(int maxRooms) { this.maxRooms = Math.max(this.minRooms, maxRooms); }

    public int getMaxDepth() { return maxDepth; }
    public void setMaxDepth(int maxDepth) { this.maxDepth = Math.max(1, maxDepth); }

    public int getMaxPartySize() { return maxPartySize; }
    public void setMaxPartySize(int maxPartySize) { this.maxPartySize = Math.max(1, Math.min(20, maxPartySize)); }

    public int getTimeLimitSeconds() { return timeLimitSeconds; }
    public void setTimeLimitSeconds(int timeLimitSeconds) { this.timeLimitSeconds = Math.max(60, timeLimitSeconds); }

    public String getDefaultLootPoolId() { return defaultLootPoolId; }
    public void setDefaultLootPoolId(String defaultLootPoolId) { this.defaultLootPoolId = defaultLootPoolId != null ? defaultLootPoolId : ""; }

    public String getDefaultMobPoolId() { return defaultMobPoolId; }
    public void setDefaultMobPoolId(String defaultMobPoolId) { this.defaultMobPoolId = defaultMobPoolId != null ? defaultMobPoolId : ""; }

    public String getBossMobId() { return bossMobId; }
    public void setBossMobId(String bossMobId) { this.bossMobId = bossMobId != null ? bossMobId : ""; }

    public double getMobSpawnChance() { return mobSpawnChance; }
    public void setMobSpawnChance(double mobSpawnChance) { this.mobSpawnChance = Math.max(0.0, Math.min(1.0, mobSpawnChance)); }

    public double getMobHealthMultiplier() { return mobHealthMultiplier; }
    public void setMobHealthMultiplier(double mobHealthMultiplier) { this.mobHealthMultiplier = Math.max(0.1, mobHealthMultiplier); }

    public double getMobDamageMultiplier() { return mobDamageMultiplier; }
    public void setMobDamageMultiplier(double mobDamageMultiplier) { this.mobDamageMultiplier = Math.max(0.1, mobDamageMultiplier); }

    public Material getSealBlock() { return sealBlock; }
    public void setSealBlock(Material sealBlock) { this.sealBlock = sealBlock != null && sealBlock.isBlock() ? sealBlock : Material.TUFF_BRICKS; }

    public List<String> getCompletionCommands() { return completionCommands; }
    public void setCompletionCommands(List<String> completionCommands) { this.completionCommands = completionCommands != null ? completionCommands : new ArrayList<>(); }

    public List<RoomEntry> getRoomPool() { return roomPool; }
    public void setRoomPool(List<RoomEntry> roomPool) { this.roomPool = roomPool != null ? roomPool : new ArrayList<>(); }
}
