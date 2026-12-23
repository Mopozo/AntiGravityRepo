package mopo.mopoDungeons.generation;

import mopo.mopoDungeons.model.BoundingBoxInt;
import mopo.mopoDungeons.model.RoomEntry;
import mopo.mopoDungeons.structure.ParsedStructureTemplate;
import org.bukkit.block.BlockFace;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.util.BlockVector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DungeonLayout {

    public static class PlacedRoom {
        private final RoomEntry entry;
        private final ParsedStructureTemplate template;
        private final BlockVector origin;
        private final StructureRotation rotation;
        private final BoundingBoxInt bounds;
        private final int depth;
        private final Set<BlockVector> connectedLocalJigsaws = new HashSet<>();

        public PlacedRoom(
                RoomEntry entry,
                ParsedStructureTemplate template,
                BlockVector origin,
                StructureRotation rotation,
                BoundingBoxInt bounds,
                int depth
        ) {
            this.entry = entry;
            this.template = template;
            this.origin = origin;
            this.rotation = rotation;
            this.bounds = bounds;
            this.depth = depth;
        }

        public RoomEntry getEntry() { return entry; }
        public ParsedStructureTemplate getTemplate() { return template; }
        public BlockVector getOrigin() { return origin; }
        public StructureRotation getRotation() { return rotation; }
        public BoundingBoxInt getBounds() { return bounds; }
        public int getDepth() { return depth; }
        public Set<BlockVector> getConnectedLocalJigsaws() { return connectedLocalJigsaws; }
    }

    public record SealedSocket(BlockVector worldPos, BlockFace worldFace) {}

    private final List<PlacedRoom> rooms = new ArrayList<>();
    private final List<SealedSocket> sealedSockets = new ArrayList<>();
    private final BlockVector plotCenter;

    public DungeonLayout(BlockVector plotCenter) {
        this.plotCenter = plotCenter;
    }

    public List<PlacedRoom> getRooms() { return rooms; }
    public List<SealedSocket> getSealedSockets() { return sealedSockets; }
    public BlockVector getPlotCenter() { return plotCenter; }

    public boolean collides(BoundingBoxInt candidate) {
        for (PlacedRoom room : rooms) {
            if (room.getBounds().intersects(candidate)) {
                return true;
            }
        }
        return false;
    }
}
