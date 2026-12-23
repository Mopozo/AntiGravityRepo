package com.mopo.crates.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

public class PlacedCrate {
    public String id;
    public String crateId;
    public String worldName;
    public double x;
    public double y;
    public double z;
    public float yaw;

    public PlacedCrate() {
    }

    public PlacedCrate(String id, String crateId, Location loc) {
        this.id = id;
        this.crateId = crateId;
        this.worldName = loc.getWorld().getName();
        this.x = Math.floor(loc.getX()) + 0.5;
        this.y = Math.floor(loc.getY());
        this.z = Math.floor(loc.getZ()) + 0.5;
        this.yaw = Math.round(loc.getYaw() / 90f) * 90f;
    }

    public Location toLocation() {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, x, y, z, yaw, 0f);
    }

    public int blockX() {
        return (int) Math.floor(x);
    }

    public int blockY() {
        return (int) Math.floor(y);
    }

    public int blockZ() {
        return (int) Math.floor(z);
    }

    public boolean isAtBlock(String world, int bx, int by, int bz) {
        if (world == null || worldName == null) return false;
        return worldName.equalsIgnoreCase(world) && blockX() == bx && blockY() == by && blockZ() == bz;
    }

    public int chunkX() {
        return blockX() >> 4;
    }

    public int chunkZ() {
        return blockZ() >> 4;
    }
}
