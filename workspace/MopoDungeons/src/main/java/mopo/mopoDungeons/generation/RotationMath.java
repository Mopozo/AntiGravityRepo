package mopo.mopoDungeons.generation;

import mopo.mopoDungeons.model.BoundingBoxInt;
import org.bukkit.block.BlockFace;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.util.BlockVector;

import java.util.ArrayList;
import java.util.List;

/**
 * Exact Minecraft StructureTemplate rotation math around pivot (0, 0, 0) with Mirror.NONE.
 */
public final class RotationMath {

    private RotationMath() {}

    public static BlockVector rotatePos(BlockVector local, StructureRotation rotation) {
        int x = local.getBlockX();
        int y = local.getBlockY();
        int z = local.getBlockZ();
        if (rotation == null) return new BlockVector(x, y, z);
        return switch (rotation) {
            case NONE -> new BlockVector(x, y, z);
            case CLOCKWISE_90 -> new BlockVector(-z, y, x);
            case CLOCKWISE_180 -> new BlockVector(-x, y, -z);
            case COUNTERCLOCKWISE_90 -> new BlockVector(z, y, -x);
        };
    }

    public static BlockVector localToWorld(BlockVector origin, BlockVector local, StructureRotation rotation) {
        BlockVector rotated = rotatePos(local, rotation);
        return new BlockVector(
                origin.getBlockX() + rotated.getBlockX(),
                origin.getBlockY() + rotated.getBlockY(),
                origin.getBlockZ() + rotated.getBlockZ()
        );
    }

    public static BlockFace rotateFace(BlockFace face, StructureRotation rotation) {
        if (face == null || rotation == null || rotation == StructureRotation.NONE) {
            return face;
        }
        return switch (rotation) {
            case NONE -> face;
            case CLOCKWISE_90 -> switch (face) {
                case NORTH -> BlockFace.EAST;
                case EAST -> BlockFace.SOUTH;
                case SOUTH -> BlockFace.WEST;
                case WEST -> BlockFace.NORTH;
                default -> face;
            };
            case CLOCKWISE_180 -> switch (face) {
                case NORTH -> BlockFace.SOUTH;
                case EAST -> BlockFace.WEST;
                case SOUTH -> BlockFace.NORTH;
                case WEST -> BlockFace.EAST;
                default -> face;
            };
            case COUNTERCLOCKWISE_90 -> switch (face) {
                case NORTH -> BlockFace.WEST;
                case WEST -> BlockFace.SOUTH;
                case SOUTH -> BlockFace.EAST;
                case EAST -> BlockFace.NORTH;
                default -> face;
            };
        };
    }

    public static List<StructureRotation> rotationsMatchingFace(
            BlockFace childLocalFace,
            BlockFace parentWorldFace,
            boolean allowRotation
    ) {
        List<StructureRotation> matches = new ArrayList<>(1);
        BlockFace desired = parentWorldFace.getOppositeFace();
        StructureRotation[] candidates = allowRotation
                ? StructureRotation.values()
                : new StructureRotation[]{StructureRotation.NONE};
        for (StructureRotation rot : candidates) {
            if (rotateFace(childLocalFace, rot) == desired) {
                matches.add(rot);
            }
        }
        return matches;
    }

    public static BoundingBoxInt computeWorldBounds(BlockVector origin, BlockVector size, StructureRotation rotation) {
        int maxX = Math.max(0, size.getBlockX() - 1);
        int maxY = Math.max(0, size.getBlockY() - 1);
        int maxZ = Math.max(0, size.getBlockZ() - 1);
        BlockVector c1 = localToWorld(origin, new BlockVector(0, 0, 0), rotation);
        BlockVector c2 = localToWorld(origin, new BlockVector(maxX, maxY, maxZ), rotation);
        return new BoundingBoxInt(
                Math.min(c1.getBlockX(), c2.getBlockX()),
                Math.min(c1.getBlockY(), c2.getBlockY()),
                Math.min(c1.getBlockZ(), c2.getBlockZ()),
                Math.max(c1.getBlockX(), c2.getBlockX()),
                Math.max(c1.getBlockY(), c2.getBlockY()),
                Math.max(c1.getBlockZ(), c2.getBlockZ())
        );
    }

    public static BlockVector offset(BlockVector pos, BlockFace face) {
        return new BlockVector(
                pos.getBlockX() + face.getModX(),
                pos.getBlockY() + face.getModY(),
                pos.getBlockZ() + face.getModZ()
        );
    }
}
