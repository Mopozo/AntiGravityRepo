package mopo.mopoDungeons.structure;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ParsedStructureTemplate {
    public record JigsawMarker(
            BlockVector localPos,
            String orientation,
            BlockFace face,
            String name,
            String target,
            String pool,
            String finalState,
            String joint
    ) {}

    public record DataBlockMarker(BlockVector localPos, String metadata) {}

    public record ContainerMarker(BlockVector localPos, Material material) {}

    private final String key;
    private final boolean custom;
    private final Structure bukkitStructure;
    private final BlockVector size;
    private final List<JigsawMarker> jigsaws;
    private final List<DataBlockMarker> dataBlocks;
    private final List<ContainerMarker> containers;
    private final Map<Material, List<BlockVector>> blocksByMaterial;

    public ParsedStructureTemplate(
            String key,
            boolean custom,
            Structure bukkitStructure,
            BlockVector size,
            List<JigsawMarker> jigsaws,
            List<DataBlockMarker> dataBlocks,
            List<ContainerMarker> containers,
            Map<Material, List<BlockVector>> blocksByMaterial
    ) {
        this.key = key;
        this.custom = custom;
        this.bukkitStructure = bukkitStructure;
        this.size = size;
        this.jigsaws = Collections.unmodifiableList(jigsaws);
        this.dataBlocks = Collections.unmodifiableList(dataBlocks);
        this.containers = Collections.unmodifiableList(containers);
        this.blocksByMaterial = blocksByMaterial;
    }

    public String getKey() { return key; }
    public boolean isCustom() { return custom; }
    public Structure getBukkitStructure() { return bukkitStructure; }
    public BlockVector getSize() { return size.clone(); }
    public List<JigsawMarker> getJigsaws() { return jigsaws; }
    public List<DataBlockMarker> getDataBlocks() { return dataBlocks; }
    public List<ContainerMarker> getContainers() { return containers; }

    public List<BlockVector> findBlocksOfMaterial(Material material) {
        if (material == null) return List.of();
        List<BlockVector> list = blocksByMaterial.get(material);
        return list == null ? List.of() : list;
    }

    public int countMatchingJigsaws(List<String> tagPatterns) {
        int count = 0;
        for (JigsawMarker marker : jigsaws) {
            if (matchesAnyTag(marker, tagPatterns)) count++;
        }
        return count;
    }

    public List<JigsawMarker> getDoorJigsaws(List<String> doorTags) {
        List<JigsawMarker> doors = new ArrayList<>();
        for (JigsawMarker marker : jigsaws) {
            if (marker.face() == BlockFace.UP || marker.face() == BlockFace.DOWN) {
                continue;
            }
            if (matchesAnyTag(marker, doorTags)) {
                doors.add(marker);
            }
        }
        return doors;
    }

    public static boolean matchesAnyTag(JigsawMarker marker, List<String> patterns) {
        String name = marker.name() == null ? "" : marker.name().toLowerCase();
        String target = marker.target() == null ? "" : marker.target().toLowerCase();
        for (String raw : patterns) {
            if (raw == null || raw.isBlank()) continue;
            String p = raw.trim().toLowerCase();
            if (p.endsWith("*")) {
                String prefix = p.substring(0, p.length() - 1);
                if (name.startsWith(prefix) || target.startsWith(prefix)) return true;
            } else if (name.equals(p) || target.equals(p)) {
                return true;
            }
        }
        return false;
    }
}
