package mopo.mopoDungeons;

import mopo.mopoDungeons.generation.RotationMath;
import mopo.mopoDungeons.model.BoundingBoxInt;
import org.bukkit.block.BlockFace;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.util.BlockVector;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RotationMathTest {

    @Test
    void rotatePosMatchesMinecraftPivot() {
        BlockVector v = new BlockVector(2, 3, 5);
        assertEquals(new BlockVector(2, 3, 5), RotationMath.rotatePos(v, StructureRotation.NONE));
        assertEquals(new BlockVector(-5, 3, 2), RotationMath.rotatePos(v, StructureRotation.CLOCKWISE_90));
        assertEquals(new BlockVector(-2, 3, -5), RotationMath.rotatePos(v, StructureRotation.CLOCKWISE_180));
        assertEquals(new BlockVector(5, 3, -2), RotationMath.rotatePos(v, StructureRotation.COUNTERCLOCKWISE_90));
    }

    @Test
    void rotateFaceCyclesClockwise() {
        assertEquals(BlockFace.EAST, RotationMath.rotateFace(BlockFace.NORTH, StructureRotation.CLOCKWISE_90));
        assertEquals(BlockFace.SOUTH, RotationMath.rotateFace(BlockFace.NORTH, StructureRotation.CLOCKWISE_180));
        assertEquals(BlockFace.WEST, RotationMath.rotateFace(BlockFace.NORTH, StructureRotation.COUNTERCLOCKWISE_90));
        assertEquals(BlockFace.UP, RotationMath.rotateFace(BlockFace.UP, StructureRotation.CLOCKWISE_90));
    }

    @Test
    void matchingRotationConnectsOppositeFacesFlush() {
        List<StructureRotation> rots = RotationMath.rotationsMatchingFace(BlockFace.NORTH, BlockFace.EAST, true);
        assertEquals(List.of(StructureRotation.COUNTERCLOCKWISE_90), rots);

        StructureRotation rot = rots.getFirst();
        assertEquals(BlockFace.WEST, RotationMath.rotateFace(BlockFace.NORTH, rot));
    }

    @Test
    void worldBoundsNoOverlapWhenRoomsPlacedFlush() {
        BlockVector parentOrigin = new BlockVector(0, 64, 0);
        BlockVector parentSize = new BlockVector(5, 7, 5);
        BoundingBoxInt parentBounds = RotationMath.computeWorldBounds(parentOrigin, parentSize, StructureRotation.NONE);

        BlockVector parentSocket = RotationMath.localToWorld(parentOrigin, new BlockVector(2, 3, 4), StructureRotation.NONE);
        BlockVector targetPos = RotationMath.offset(parentSocket, BlockFace.SOUTH);

        BlockVector childLocalDoor = new BlockVector(2, 3, 0);
        BlockVector childOrigin = new BlockVector(
                targetPos.getBlockX() - childLocalDoor.getBlockX(),
                targetPos.getBlockY() - childLocalDoor.getBlockY(),
                targetPos.getBlockZ() - childLocalDoor.getBlockZ()
        );
        BoundingBoxInt childBounds = RotationMath.computeWorldBounds(childOrigin, parentSize, StructureRotation.NONE);

        assertFalse(parentBounds.intersects(childBounds));
        assertEquals(parentBounds.maxZ() + 1, childBounds.minZ());
    }
}
