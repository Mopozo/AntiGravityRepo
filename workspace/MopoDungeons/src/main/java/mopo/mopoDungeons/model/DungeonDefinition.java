package mopo.mopoDungeons.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DungeonDefinition {
    private final String id;
    private String displayName;
    private List<String> description;
    private Material icon;
    private boolean enabled;
    private final LinkedHashMap<String, FloorDefinition> floors;

    public DungeonDefinition(String id, String displayName) {
        this.id = id;
        this.displayName = displayName != null ? displayName : id;
        this.description = new ArrayList<>();
        this.icon = Material.SPAWNER;
        this.enabled = true;
        this.floors = new LinkedHashMap<>();
    }

    public String getId() { return id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public List<String> getDescription() { return description; }
    public void setDescription(List<String> description) { this.description = description != null ? description : new ArrayList<>(); }

    public Material getIcon() { return icon; }
    public void setIcon(Material icon) { this.icon = icon != null && icon.isItem() ? icon : Material.SPAWNER; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public Map<String, FloorDefinition> getFloors() { return floors; }

    public FloorDefinition getFloor(String floorId) {
        return floorId == null ? null : floors.get(floorId.toLowerCase());
    }

    public FloorDefinition getFirstFloor() {
        return floors.values().stream().findFirst().orElse(null);
    }

    public void addFloor(FloorDefinition floor) {
        floors.put(floor.getId().toLowerCase(), floor);
    }

    public void removeFloor(String floorId) {
        if (floorId != null) {
            floors.remove(floorId.toLowerCase());
        }
    }

    public int getTotalRoomEntries() {
        int total = 0;
        for (FloorDefinition floor : floors.values()) {
            total += floor.getRoomPool().size();
        }
        return total;
    }
}
