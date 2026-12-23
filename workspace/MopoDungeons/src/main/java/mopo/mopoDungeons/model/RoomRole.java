package mopo.mopoDungeons.model;

import org.bukkit.Material;

public enum RoomRole {
    START("Start Room", "<green>", Material.EMERALD_BLOCK),
    NORMAL("Normal Room", "<aqua>", Material.STONE_BRICKS),
    CORRIDOR("Corridor", "<gray>", Material.COBBLESTONE_WALL),
    LOOT("Loot Room", "<gold>", Material.CHEST),
    BOSS("Boss Room", "<red>", Material.WITHER_SKELETON_SKULL),
    DEAD_END("Dead End Cap", "<dark_gray>", Material.CRACKED_STONE_BRICKS);

    private final String displayName;
    private final String colorTag;
    private final Material icon;

    RoomRole(String displayName, String colorTag, Material icon) {
        this.displayName = displayName;
        this.colorTag = colorTag;
        this.icon = icon;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getColorTag() {
        return colorTag;
    }

    public String getFormattedName() {
        return colorTag + displayName;
    }

    public Material getIcon() {
        return icon;
    }

    public RoomRole next() {
        RoomRole[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static RoomRole fromString(String value, RoomRole fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
