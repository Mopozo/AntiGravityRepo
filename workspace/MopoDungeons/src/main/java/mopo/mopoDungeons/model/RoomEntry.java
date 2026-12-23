package mopo.mopoDungeons.model;

import org.bukkit.Material;

public class RoomEntry {
    private String structureKey;
    private String displayName;
    private RoomRole role;
    private double weight;
    private int minCount;
    private int maxCount; // -1 = unlimited
    private boolean allowRotation;
    private Material customMobMarkerBlock; // nullable
    private String customLootPoolId; // nullable
    private String customMobPoolId; // nullable

    public RoomEntry(String structureKey, String displayName, RoomRole role, double weight) {
        this(structureKey, displayName, role, weight, 0, -1, true, null, null, null);
    }

    public RoomEntry(
            String structureKey,
            String displayName,
            RoomRole role,
            double weight,
            int minCount,
            int maxCount,
            boolean allowRotation,
            Material customMobMarkerBlock,
            String customLootPoolId,
            String customMobPoolId
    ) {
        this.structureKey = structureKey;
        this.displayName = displayName != null && !displayName.isBlank() ? displayName : prettifyKey(structureKey);
        this.role = role != null ? role : RoomRole.NORMAL;
        this.weight = Math.max(0.1, weight);
        this.minCount = Math.max(0, minCount);
        this.maxCount = maxCount < 0 ? -1 : Math.max(this.minCount, maxCount);
        this.allowRotation = allowRotation;
        this.customMobMarkerBlock = customMobMarkerBlock;
        this.customLootPoolId = blankToNull(customLootPoolId);
        this.customMobPoolId = blankToNull(customMobPoolId);
    }

    public static String prettifyKey(String key) {
        if (key == null || key.isBlank()) return "Unknown Room";
        String tail = key.contains("/") ? key.substring(key.lastIndexOf('/') + 1) : key;
        if (tail.contains(":")) tail = tail.substring(tail.lastIndexOf(':') + 1);
        String[] parts = tail.split("[_\\-]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? key : sb.toString();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public String getStructureKey() { return structureKey; }
    public void setStructureKey(String structureKey) { this.structureKey = structureKey; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public RoomRole getRole() { return role; }
    public void setRole(RoomRole role) { this.role = role != null ? role : RoomRole.NORMAL; }

    public double getWeight() { return weight; }
    public void setWeight(double weight) { this.weight = Math.max(0.1, weight); }

    public int getMinCount() { return minCount; }
    public void setMinCount(int minCount) {
        this.minCount = Math.max(0, minCount);
        if (this.maxCount >= 0 && this.maxCount < this.minCount) {
            this.maxCount = this.minCount;
        }
    }

    public int getMaxCount() { return maxCount; }
    public void setMaxCount(int maxCount) { this.maxCount = maxCount < 0 ? -1 : Math.max(this.minCount, maxCount); }

    public boolean isAllowRotation() { return allowRotation; }
    public void setAllowRotation(boolean allowRotation) { this.allowRotation = allowRotation; }

    public Material getCustomMobMarkerBlock() { return customMobMarkerBlock; }
    public void setCustomMobMarkerBlock(Material customMobMarkerBlock) { this.customMobMarkerBlock = customMobMarkerBlock; }

    public String getCustomLootPoolId() { return customLootPoolId; }
    public void setCustomLootPoolId(String customLootPoolId) { this.customLootPoolId = blankToNull(customLootPoolId); }

    public String getCustomMobPoolId() { return customMobPoolId; }
    public void setCustomMobPoolId(String customMobPoolId) { this.customMobPoolId = blankToNull(customMobPoolId); }
}
