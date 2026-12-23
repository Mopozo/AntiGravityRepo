package mopo.mopoDungeons.model;

public record BoundingBoxInt(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public boolean intersects(BoundingBoxInt other) {
        return this.minX <= other.maxX && this.maxX >= other.minX
                && this.minY <= other.maxY && this.maxY >= other.minY
                && this.minZ <= other.maxZ && this.maxZ >= other.minZ;
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public BoundingBoxInt expand(int padding) {
        return new BoundingBoxInt(
                minX - padding, minY - padding, minZ - padding,
                maxX + padding, maxY + padding, maxZ + padding
        );
    }
}
