package mopo.mopoDungeons.model;

import java.util.ArrayList;
import java.util.List;

public class MobPool {
    private final String id;
    private String displayName;
    private final List<MobPoolEntry> entries;

    public MobPool(String id, String displayName) {
        this.id = id;
        this.displayName = displayName != null ? displayName : id;
        this.entries = new ArrayList<>();
    }

    public double getTotalWeight() {
        double total = 0.0;
        for (MobPoolEntry entry : entries) {
            total += entry.getWeight();
        }
        return total;
    }

    public String getId() { return id; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public List<MobPoolEntry> getEntries() { return entries; }
}
