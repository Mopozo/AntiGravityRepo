package mopo.mopoDungeons.structure;

import org.bukkit.Location;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SelectionManager {

    public static class Selection {
        private Location pos1;
        private Location pos2;

        public Location getPos1() { return pos1; }
        public void setPos1(Location pos1) { this.pos1 = pos1; }

        public Location getPos2() { return pos2; }
        public void setPos2(Location pos2) { this.pos2 = pos2; }

        public boolean isComplete() {
            return pos1 != null && pos2 != null && pos1.getWorld() != null && pos1.getWorld().equals(pos2.getWorld());
        }

        public String describeSize() {
            if (!isComplete()) return "incomplete";
            int dx = Math.abs(pos1.getBlockX() - pos2.getBlockX()) + 1;
            int dy = Math.abs(pos1.getBlockY() - pos2.getBlockY()) + 1;
            int dz = Math.abs(pos1.getBlockZ() - pos2.getBlockZ()) + 1;
            long vol = (long) dx * dy * dz;
            return dx + "x" + dy + "x" + dz + " (" + vol + " blocks)";
        }
    }

    private final Map<UUID, Selection> selections = new ConcurrentHashMap<>();

    public Selection getOrCreate(UUID playerId) {
        return selections.computeIfAbsent(playerId, ignored -> new Selection());
    }

    public Selection get(UUID playerId) {
        return selections.get(playerId);
    }

    public void setPos1(UUID playerId, Location loc) {
        getOrCreate(playerId).setPos1(loc.toBlockLocation());
    }

    public void setPos2(UUID playerId, Location loc) {
        getOrCreate(playerId).setPos2(loc.toBlockLocation());
    }

    public void clear(UUID playerId) {
        selections.remove(playerId);
    }
}
