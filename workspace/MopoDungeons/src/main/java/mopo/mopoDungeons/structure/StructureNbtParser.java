package mopo.mopoDungeons.structure;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.util.BlockVector;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Pure-Java reader for Minecraft structure .nbt files.
 * Supports both MC 26.3 palette schema ("id"/"properties") and legacy schema ("Name"/"Properties").
 */
public final class StructureNbtParser {

    public record ParsedRawStructure(
            BlockVector size,
            List<ParsedStructureTemplate.JigsawMarker> jigsaws,
            List<ParsedStructureTemplate.DataBlockMarker> dataBlocks,
            List<ParsedStructureTemplate.ContainerMarker> containers,
            Map<Material, List<BlockVector>> blocksByMaterial
    ) {}

    private static final byte TAG_END = 0;
    private static final byte TAG_BYTE = 1;
    private static final byte TAG_SHORT = 2;
    private static final byte TAG_INT = 3;
    private static final byte TAG_LONG = 4;
    private static final byte TAG_FLOAT = 5;
    private static final byte TAG_DOUBLE = 6;
    private static final byte TAG_BYTE_ARRAY = 7;
    private static final byte TAG_STRING = 8;
    private static final byte TAG_LIST = 9;
    private static final byte TAG_COMPOUND = 10;
    private static final byte TAG_INT_ARRAY = 11;
    private static final byte TAG_LONG_ARRAY = 12;

    private StructureNbtParser() {}

    @SuppressWarnings("unchecked")
    public static ParsedRawStructure parse(byte[] rawBytes) throws IOException {
        InputStream in = openPossiblyGzipped(rawBytes);
        Map<String, Object> root;
        try (DataInputStream dis = new DataInputStream(new BufferedInputStream(in))) {
            byte rootType = dis.readByte();
            if (rootType != TAG_COMPOUND) {
                throw new IOException("Expected NBT compound root tag, got type " + rootType);
            }
            dis.readUTF(); // root name
            root = (Map<String, Object>) readTagPayload(dis, TAG_COMPOUND);
        }

        BlockVector size = readBlockVector(root.get("size"));
        List<Map<String, Object>> palette = readPalette(root);
        List<Map<String, Object>> blocks = (List<Map<String, Object>>) root.getOrDefault("blocks", List.of());

        List<ParsedStructureTemplate.JigsawMarker> jigsaws = new ArrayList<>();
        List<ParsedStructureTemplate.DataBlockMarker> dataBlocks = new ArrayList<>();
        List<ParsedStructureTemplate.ContainerMarker> containers = new ArrayList<>();
        Map<Material, List<BlockVector>> blocksByMaterial = new EnumMap<>(Material.class);

        for (Map<String, Object> blockTag : blocks) {
            int stateIdx = toInt(blockTag.get("state"));
            if (stateIdx < 0 || stateIdx >= palette.size()) continue;
            Map<String, Object> stateTag = palette.get(stateIdx);
            // Support MC 26.3 ("id"/"properties") and legacy ("Name"/"Properties")
            String blockId = getString(stateTag, "id", getString(stateTag, "Name", ""));
            if (blockId.isEmpty()) continue;

            Map<String, Object> props = getCompound(stateTag, "properties");
            if (props == null) props = getCompound(stateTag, "Properties");
            BlockVector pos = readBlockVector(blockTag.get("pos"));
            Map<String, Object> nbt = getCompound(blockTag, "nbt");

            String normalizedId = blockId.toLowerCase(Locale.ROOT);
            if (normalizedId.equals("minecraft:air") || normalizedId.equals("minecraft:cave_air")
                    || normalizedId.equals("minecraft:void_air") || normalizedId.equals("minecraft:structure_void")) {
                continue;
            }

            Material mat = resolveMaterial(normalizedId);
            if (mat != null) {
                blocksByMaterial.computeIfAbsent(mat, ignored -> new ArrayList<>()).add(pos);
            }

            if (normalizedId.equals("minecraft:jigsaw")) {
                String orientation = props != null ? getString(props, "orientation", "north_up") : "north_up";
                BlockFace face = orientationToFace(orientation);
                String name = nbt != null ? getString(nbt, "name", "minecraft:empty") : "minecraft:empty";
                String target = nbt != null ? getString(nbt, "target", "minecraft:empty") : "minecraft:empty";
                String pool = nbt != null ? getString(nbt, "pool", "minecraft:empty") : "minecraft:empty";
                String finalState = nbt != null ? getString(nbt, "final_state", "minecraft:air") : "minecraft:air";
                String joint = nbt != null ? getString(nbt, "joint", "rollable") : "rollable";
                jigsaws.add(new ParsedStructureTemplate.JigsawMarker(pos, orientation, face, name, target, pool, finalState, joint));
            } else if (normalizedId.equals("minecraft:structure_block") && nbt != null) {
                String mode = getString(nbt, "mode", "").toUpperCase(Locale.ROOT);
                if ("DATA".equals(mode)) {
                    String metadata = getString(nbt, "metadata", "");
                    if (!metadata.isBlank()) {
                        dataBlocks.add(new ParsedStructureTemplate.DataBlockMarker(pos, metadata.trim()));
                    }
                }
            } else if (isLootContainer(mat)) {
                containers.add(new ParsedStructureTemplate.ContainerMarker(pos, mat));
            }
        }

        return new ParsedRawStructure(size, jigsaws, dataBlocks, containers, blocksByMaterial);
    }

    public static BlockFace orientationToFace(String orientation) {
        if (orientation == null) return BlockFace.NORTH;
        String lower = orientation.toLowerCase(Locale.ROOT);
        if (lower.startsWith("north")) return BlockFace.NORTH;
        if (lower.startsWith("south")) return BlockFace.SOUTH;
        if (lower.startsWith("east")) return BlockFace.EAST;
        if (lower.startsWith("west")) return BlockFace.WEST;
        if (lower.startsWith("up")) return BlockFace.UP;
        if (lower.startsWith("down")) return BlockFace.DOWN;
        return BlockFace.NORTH;
    }

    public static boolean isLootContainer(Material mat) {
        if (mat == null) return false;
        if (mat == Material.CHEST || mat == Material.TRAPPED_CHEST || mat == Material.BARREL
                || mat == Material.DISPENSER || mat == Material.DROPPER || mat == Material.HOPPER
                || mat == Material.SHULKER_BOX) {
            return true;
        }
        return mat.name().endsWith("_SHULKER_BOX");
    }

    private static Material resolveMaterial(String namespacedId) {
        String plain = namespacedId.contains(":") ? namespacedId.substring(namespacedId.indexOf(':') + 1) : namespacedId;
        return Material.matchMaterial(plain.toUpperCase(Locale.ROOT));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> readPalette(Map<String, Object> root) {
        Object direct = root.get("palette");
        if (direct instanceof List<?> list) {
            return (List<Map<String, Object>>) list;
        }
        Object multi = root.get("palettes");
        if (multi instanceof List<?> palettes && !palettes.isEmpty() && palettes.getFirst() instanceof List<?> first) {
            return (List<Map<String, Object>>) first;
        }
        return List.of();
    }

    private static BlockVector readBlockVector(Object obj) {
        if (obj instanceof List<?> list && list.size() >= 3) {
            return new BlockVector(toInt(list.get(0)), toInt(list.get(1)), toInt(list.get(2)));
        }
        return new BlockVector(0, 0, 0);
    }

    private static String getString(Map<String, Object> map, String key, String fallback) {
        Object val = map.get(key);
        return val instanceof String s ? s : fallback;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getCompound(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val instanceof Map<?, ?> ? (Map<String, Object>) val : null;
    }

    private static int toInt(Object val) {
        return val instanceof Number n ? n.intValue() : 0;
    }

    private static InputStream openPossiblyGzipped(byte[] bytes) throws IOException {
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0x1F && (bytes[1] & 0xFF) == 0x8B) {
            return new GZIPInputStream(new ByteArrayInputStream(bytes));
        }
        return new ByteArrayInputStream(bytes);
    }

    private static Object readTagPayload(DataInputStream dis, byte type) throws IOException {
        return switch (type) {
            case TAG_END -> null;
            case TAG_BYTE -> dis.readByte();
            case TAG_SHORT -> dis.readShort();
            case TAG_INT -> dis.readInt();
            case TAG_LONG -> dis.readLong();
            case TAG_FLOAT -> dis.readFloat();
            case TAG_DOUBLE -> dis.readDouble();
            case TAG_BYTE_ARRAY -> {
                int len = dis.readInt();
                byte[] arr = new byte[len];
                dis.readFully(arr);
                yield arr;
            }
            case TAG_STRING -> dis.readUTF();
            case TAG_LIST -> {
                byte elemType = dis.readByte();
                int len = dis.readInt();
                List<Object> list = new ArrayList<>(Math.max(0, len));
                for (int i = 0; i < len; i++) {
                    list.add(readTagPayload(dis, elemType));
                }
                yield list;
            }
            case TAG_COMPOUND -> {
                Map<String, Object> map = new HashMap<>();
                while (true) {
                    byte childType;
                    try {
                        childType = dis.readByte();
                    } catch (EOFException eof) {
                        break;
                    }
                    if (childType == TAG_END) break;
                    String name = dis.readUTF();
                    map.put(name, readTagPayload(dis, childType));
                }
                yield map;
            }
            case TAG_INT_ARRAY -> {
                int len = dis.readInt();
                int[] arr = new int[len];
                for (int i = 0; i < len; i++) arr[i] = dis.readInt();
                yield arr;
            }
            case TAG_LONG_ARRAY -> {
                int len = dis.readInt();
                long[] arr = new long[len];
                for (int i = 0; i < len; i++) arr[i] = dis.readLong();
                yield arr;
            }
            default -> throw new IOException("Unknown NBT tag type: " + type);
        };
    }
}
