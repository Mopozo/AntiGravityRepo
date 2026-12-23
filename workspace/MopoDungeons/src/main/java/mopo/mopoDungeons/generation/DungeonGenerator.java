package mopo.mopoDungeons.generation;

import mopo.mopoDungeons.instance.DungeonRun;
import mopo.mopoDungeons.model.BoundingBoxInt;
import mopo.mopoDungeons.model.CustomMobDefinition;
import mopo.mopoDungeons.model.FloorDefinition;
import mopo.mopoDungeons.model.LootPool;
import mopo.mopoDungeons.model.MobPool;
import mopo.mopoDungeons.model.MobPoolEntry;
import mopo.mopoDungeons.model.RoomEntry;
import mopo.mopoDungeons.model.RoomRole;
import mopo.mopoDungeons.storage.ConfigManager;
import mopo.mopoDungeons.storage.DungeonStorage;
import mopo.mopoDungeons.structure.ParsedStructureTemplate;
import mopo.mopoDungeons.structure.StructureRepository;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BlockVector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class DungeonGenerator {

    private record OpenSocket(
            DungeonLayout.PlacedRoom room,
            ParsedStructureTemplate.JigsawMarker marker,
            BlockVector worldPos,
            BlockFace worldFace,
            int depth
    ) {}

    private record PendingMob(Location location, String explicitMobId, RoomEntry roomEntry, boolean boss) {}

    private final JavaPlugin plugin;
    private final StructureRepository structureRepository;
    private final DungeonStorage storage;
    private final ConfigManager config;

    public DungeonGenerator(
            JavaPlugin plugin,
            StructureRepository structureRepository,
            DungeonStorage storage,
            ConfigManager config
    ) {
        this.plugin = plugin;
        this.structureRepository = structureRepository;
        this.storage = storage;
        this.config = config;
    }

    public DungeonLayout generateLayout(FloorDefinition floor, BlockVector plotCenter, int maxHalfExtent, Random random) {
        DungeonLayout layout = new DungeonLayout(plotCenter);
        List<String> doorTags = config.getDoorJigsawTags();

        Map<RoomEntry, ParsedStructureTemplate> templates = new HashMap<>();
        for (RoomEntry entry : floor.getRoomPool()) {
            ParsedStructureTemplate template = structureRepository.loadTemplate(entry.getStructureKey());
            if (template != null) {
                templates.put(entry, template);
            } else {
                plugin.getLogger().warning("Skipping missing room structure '" + entry.getStructureKey()
                        + "' in floor '" + floor.getId() + "'.");
            }
        }
        if (templates.isEmpty()) {
            return layout;
        }

        // 1. Place START room
        List<RoomEntry> startCandidates = filterByRoles(templates.keySet(), Set.of(RoomRole.START));
        if (startCandidates.isEmpty()) {
            startCandidates = new ArrayList<>(templates.keySet());
        }
        RoomEntry startEntry = pickWeightedRoom(startCandidates, random);
        ParsedStructureTemplate startTemplate = templates.get(startEntry);
        StructureRotation startRot = startEntry.isAllowRotation()
                ? StructureRotation.values()[random.nextInt(4)]
                : StructureRotation.NONE;

        BlockVector startCenterOffset = RotationMath.rotatePos(
                new BlockVector(startTemplate.getSize().getBlockX() / 2, 0, startTemplate.getSize().getBlockZ() / 2),
                startRot
        );
        BlockVector startOrigin = new BlockVector(
                plotCenter.getBlockX() - startCenterOffset.getBlockX(),
                plotCenter.getBlockY(),
                plotCenter.getBlockZ() - startCenterOffset.getBlockZ()
        );
        BoundingBoxInt startBounds = RotationMath.computeWorldBounds(startOrigin, startTemplate.getSize(), startRot);
        DungeonLayout.PlacedRoom startRoom = new DungeonLayout.PlacedRoom(startEntry, startTemplate, startOrigin, startRot, startBounds, 0);
        layout.getRooms().add(startRoom);

        Map<RoomEntry, Integer> usedCounts = new HashMap<>();
        usedCounts.put(startEntry, 1);

        List<OpenSocket> frontier = new ArrayList<>();
        addRoomSockets(startRoom, doorTags, frontier);

        int targetRooms = floor.getMinRooms() + (floor.getMaxRooms() > floor.getMinRooms()
                ? random.nextInt(floor.getMaxRooms() - floor.getMinRooms() + 1) : 0);

        BoundingBoxInt plotBounds = new BoundingBoxInt(
                plotCenter.getBlockX() - maxHalfExtent, 10, plotCenter.getBlockZ() - maxHalfExtent,
                plotCenter.getBlockX() + maxHalfExtent, 280, plotCenter.getBlockZ() + maxHalfExtent
        );

        // 2. Grow main dungeon graph
        Set<RoomRole> bodyRoles = Set.of(RoomRole.NORMAL, RoomRole.CORRIDOR, RoomRole.LOOT);
        int safetyIterations = Math.max(80, targetRooms * 25);
        while (!frontier.isEmpty() && layout.getRooms().size() < targetRooms && safetyIterations-- > 0) {
            // Bias slightly toward earlier sockets for branching, with randomness
            int pickIdx = random.nextInt(Math.min(frontier.size(), 4));
            if (random.nextDouble() < 0.35) pickIdx = random.nextInt(frontier.size());
            OpenSocket parent = frontier.remove(pickIdx);

            if (parent.depth() >= floor.getMaxDepth()) {
                layout.getSealedSockets().add(new DungeonLayout.SealedSocket(parent.worldPos(), parent.worldFace()));
                continue;
            }

            List<RoomEntry> eligible = new ArrayList<>();
            for (RoomEntry entry : templates.keySet()) {
                if (!bodyRoles.contains(entry.getRole())) continue;
                int used = usedCounts.getOrDefault(entry, 0);
                if (entry.getMaxCount() >= 0 && used >= entry.getMaxCount()) continue;
                eligible.add(entry);
            }
            if (eligible.isEmpty()) {
                layout.getSealedSockets().add(new DungeonLayout.SealedSocket(parent.worldPos(), parent.worldFace()));
                continue;
            }

            DungeonLayout.PlacedRoom attached = tryAttachRoom(layout, parent, eligible, templates, doorTags, plotBounds, random);
            if (attached != null) {
                usedCounts.merge(attached.getEntry(), 1, Integer::sum);
                addRoomSockets(attached, doorTags, frontier);
            } else {
                layout.getSealedSockets().add(new DungeonLayout.SealedSocket(parent.worldPos(), parent.worldFace()));
            }
        }

        // 3. Attach BOSS room at the deepest open socket
        List<RoomEntry> bossCandidates = filterByRoles(templates.keySet(), Set.of(RoomRole.BOSS));
        if (!bossCandidates.isEmpty() && !frontier.isEmpty()) {
            frontier.sort(Comparator.comparingInt(OpenSocket::depth).reversed());
            for (int i = 0; i < frontier.size(); i++) {
                OpenSocket parent = frontier.get(i);
                DungeonLayout.PlacedRoom boss = tryAttachRoom(layout, parent, bossCandidates, templates, doorTags, plotBounds, random);
                if (boss != null) {
                    frontier.remove(i);
                    addRoomSockets(boss, doorTags, frontier);
                    break;
                }
            }
        }

        // 4. Cap remaining open sockets with DEAD_END rooms or seal them
        List<RoomEntry> deadEndCandidates = filterByRoles(templates.keySet(), Set.of(RoomRole.DEAD_END));
        for (OpenSocket remaining : frontier) {
            if (!deadEndCandidates.isEmpty()) {
                DungeonLayout.PlacedRoom cap = tryAttachRoom(layout, remaining, deadEndCandidates, templates, doorTags, plotBounds, random);
                if (cap != null) continue;
            }
            layout.getSealedSockets().add(new DungeonLayout.SealedSocket(remaining.worldPos(), remaining.worldFace()));
        }

        return layout;
    }

    private DungeonLayout.PlacedRoom tryAttachRoom(
            DungeonLayout layout,
            OpenSocket parent,
            List<RoomEntry> candidates,
            Map<RoomEntry, ParsedStructureTemplate> templates,
            List<String> doorTags,
            BoundingBoxInt plotBounds,
            Random random
    ) {
        List<RoomEntry> ordered = weightedShuffle(candidates, random);
        BlockVector targetWorldPos = RotationMath.offset(parent.worldPos(), parent.worldFace());

        for (RoomEntry candidate : ordered) {
            ParsedStructureTemplate template = templates.get(candidate);
            List<ParsedStructureTemplate.JigsawMarker> doors = new ArrayList<>(template.getDoorJigsaws(doorTags));
            if (doors.isEmpty()) continue;
            Collections.shuffle(doors, random);

            for (ParsedStructureTemplate.JigsawMarker childDoor : doors) {
                List<StructureRotation> rots = RotationMath.rotationsMatchingFace(
                        childDoor.face(), parent.worldFace(), candidate.isAllowRotation()
                );
                Collections.shuffle(rots, random);

                for (StructureRotation rot : rots) {
                    BlockVector rotatedChildDoor = RotationMath.rotatePos(childDoor.localPos(), rot);
                    BlockVector origin = new BlockVector(
                            targetWorldPos.getBlockX() - rotatedChildDoor.getBlockX(),
                            targetWorldPos.getBlockY() - rotatedChildDoor.getBlockY(),
                            targetWorldPos.getBlockZ() - rotatedChildDoor.getBlockZ()
                    );
                    BoundingBoxInt bounds = RotationMath.computeWorldBounds(origin, template.getSize(), rot);
                    if (!isInsideBounds(bounds, plotBounds)) continue;
                    if (layout.collides(bounds)) continue;

                    parent.room().getConnectedLocalJigsaws().add(parent.marker().localPos());
                    DungeonLayout.PlacedRoom placed = new DungeonLayout.PlacedRoom(
                            candidate, template, origin, rot, bounds, parent.depth() + 1
                    );
                    placed.getConnectedLocalJigsaws().add(childDoor.localPos());
                    layout.getRooms().add(placed);
                    return placed;
                }
            }
        }
        return null;
    }

    private void addRoomSockets(DungeonLayout.PlacedRoom room, List<String> doorTags, List<OpenSocket> out) {
        for (ParsedStructureTemplate.JigsawMarker marker : room.getTemplate().getDoorJigsaws(doorTags)) {
            if (room.getConnectedLocalJigsaws().contains(marker.localPos())) continue;
            BlockVector worldPos = RotationMath.localToWorld(room.getOrigin(), marker.localPos(), room.getRotation());
            BlockFace worldFace = RotationMath.rotateFace(marker.face(), room.getRotation());
            out.add(new OpenSocket(room, marker, worldPos, worldFace, room.getDepth()));
        }
    }

    public void placeLayoutBatched(World world, DungeonLayout layout, DungeonRun run, Runnable onComplete) {
        List<DungeonLayout.PlacedRoom> rooms = layout.getRooms();
        int perTick = Math.max(1, config.getRoomsPlacedPerTick());
        Random random = new Random();
        List<PendingMob> pendingMobs = new ArrayList<>();
        Set<BlockVector> placedLootCoords = new HashSet<>();

        int[] index = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (run.isCancelled() || run.isEnding()) {
                task.cancel();
                return;
            }
            int placedNow = 0;
            while (index[0] < rooms.size() && placedNow < perTick) {
                DungeonLayout.PlacedRoom room = rooms.get(index[0]++);
                placeSingleRoom(world, room, run, random, pendingMobs, placedLootCoords);
                placedNow++;
            }

            if (index[0] >= rooms.size()) {
                task.cancel();
                // Seal unconnected doorways so players cannot fall into the void
                Material sealMat = run.getFloor().getSealBlock();
                for (DungeonLayout.SealedSocket sealed : layout.getSealedSockets()) {
                    Block block = world.getBlockAt(sealed.worldPos().getBlockX(), sealed.worldPos().getBlockY(), sealed.worldPos().getBlockZ());
                    if (block.getType().isAir() || block.getType() == Material.JIGSAW) {
                        block.setType(sealMat, false);
                    }
                }
                // Spawn mobs
                spawnQueuedMobs(pendingMobs, run, random);
                // Ensure safe spawn location in START room
                if (run.getSpawnLocation() == null && !rooms.isEmpty()) {
                    run.setSpawnLocation(findSafeSpawnInRoom(world, rooms.getFirst()));
                }
                if (onComplete != null) onComplete.run();
            }
        }, 1L, 1L);
    }

    private void placeSingleRoom(
            World world,
            DungeonLayout.PlacedRoom room,
            DungeonRun run,
            Random random,
            List<PendingMob> pendingMobs,
            Set<BlockVector> placedLootCoords
    ) {
        FloorDefinition floor = run.getFloor();
        RoomEntry entry = room.getEntry();
        ParsedStructureTemplate template = room.getTemplate();
        BlockVector origin = room.getOrigin();
        StructureRotation rot = room.getRotation();

        Location originLoc = new Location(world, origin.getBlockX(), origin.getBlockY(), origin.getBlockZ());
        template.getBukkitStructure().place(originLoc, false, rot, Mirror.NONE, -1, 1.0f, random);

        String roomLootPoolId = entry.getCustomLootPoolId() != null ? entry.getCustomLootPoolId() : floor.getDefaultLootPoolId();
        LootPool lootPool = storage.getLootPool(roomLootPoolId);

        List<String> doorTags = config.getDoorJigsawTags();
        List<String> mobTags = config.getMobJigsawTags();
        List<String> bossTags = config.getBossJigsawTags();
        List<String> lootTags = config.getLootJigsawTags();
        List<String> spawnTags = config.getSpawnJigsawTags();

        boolean bossMarkerFound = false;

        // 1. Process all Jigsaw blocks (markers + cleanup)
        for (ParsedStructureTemplate.JigsawMarker marker : template.getJigsaws()) {
            BlockVector wp = RotationMath.localToWorld(origin, marker.localPos(), rot);
            Block block = world.getBlockAt(wp.getBlockX(), wp.getBlockY(), wp.getBlockZ());
            BlockFace worldFace = RotationMath.rotateFace(marker.face(), rot);

            if (ParsedStructureTemplate.matchesAnyTag(marker, spawnTags)) {
                replaceWithFinalState(block, marker.finalState(), rot);
                if (entry.getRole() == RoomRole.START) {
                    run.setSpawnLocation(new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5));
                }
            } else if (ParsedStructureTemplate.matchesAnyTag(marker, bossTags)) {
                block.setType(Material.AIR, false);
                pendingMobs.add(new PendingMob(
                        new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5),
                        floor.getBossMobId(), entry, true
                ));
                bossMarkerFound = true;
            } else if (ParsedStructureTemplate.matchesAnyTag(marker, mobTags)) {
                replaceWithFinalState(block, marker.finalState(), rot);
                String explicit = extractExplicitId(marker.name(), "mob:");
                pendingMobs.add(new PendingMob(
                        new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5),
                        explicit, entry, false
                ));
            } else if (ParsedStructureTemplate.matchesAnyTag(marker, lootTags)) {
                boolean barrel = marker.name().toLowerCase(Locale.ROOT).contains("barrel")
                        || marker.target().toLowerCase(Locale.ROOT).contains("barrel");
                placeLootContainer(block, barrel ? Material.BARREL : Material.CHEST, worldFace);
                if (lootPool != null && placedLootCoords.add(wp) && VanillaLootPlacer.populateContainer(block, lootPool, random)) {
                    run.incrementTotalChests();
                }
            } else if (ParsedStructureTemplate.matchesAnyTag(marker, doorTags)) {
                if (room.getConnectedLocalJigsaws().contains(marker.localPos())) {
                    replaceWithFinalState(block, marker.finalState(), rot);
                } else {
                    block.setType(floor.getSealBlock(), false);
                }
            } else {
                // Any other vanilla jigsaw (decor, addon, dispensers, vaults) -> final_state
                replaceWithFinalState(block, marker.finalState(), rot);
            }
        }

        // 2. Process DATA structure blocks
        for (ParsedStructureTemplate.DataBlockMarker data : template.getDataBlocks()) {
            BlockVector wp = RotationMath.localToWorld(origin, data.localPos(), rot);
            Block block = world.getBlockAt(wp.getBlockX(), wp.getBlockY(), wp.getBlockZ());
            String meta = data.metadata().trim();
            String lower = meta.toLowerCase(Locale.ROOT);
            block.setType(Material.AIR, false);

            if (lower.equals("spawn") || lower.equals("player_spawn")) {
                if (entry.getRole() == RoomRole.START) {
                    run.setSpawnLocation(new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5));
                }
            } else if (lower.equals("boss") || lower.startsWith("boss:")) {
                String bossId = lower.startsWith("boss:") ? meta.substring(5).trim() : floor.getBossMobId();
                pendingMobs.add(new PendingMob(
                        new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5),
                        bossId, entry, true
                ));
                bossMarkerFound = true;
            } else if (lower.equals("mob") || lower.startsWith("mob:")) {
                String mobId = lower.startsWith("mob:") ? meta.substring(4).trim() : null;
                pendingMobs.add(new PendingMob(
                        new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5),
                        mobId, entry, false
                ));
            } else if (lower.equals("loot") || lower.startsWith("loot:") || lower.equals("chest") || lower.equals("barrel")) {
                Material containerMat = lower.equals("barrel") ? Material.BARREL : Material.CHEST;
                placeLootContainer(block, containerMat, BlockFace.NORTH);
                LootPool customPool = lower.startsWith("loot:") ? storage.getLootPool(meta.substring(5).trim()) : lootPool;
                if (customPool != null && placedLootCoords.add(wp) && VanillaLootPlacer.populateContainer(block, customPool, random)) {
                    run.incrementTotalChests();
                }
            }
        }

        // 3. Process custom mob marker block (per room entry override)
        if (entry.getCustomMobMarkerBlock() != null) {
            for (BlockVector localPos : template.findBlocksOfMaterial(entry.getCustomMobMarkerBlock())) {
                BlockVector wp = RotationMath.localToWorld(origin, localPos, rot);
                world.getBlockAt(wp.getBlockX(), wp.getBlockY(), wp.getBlockZ()).setType(Material.AIR, false);
                pendingMobs.add(new PendingMob(
                        new Location(world, wp.getBlockX() + 0.5, wp.getBlockY(), wp.getBlockZ() + 0.5),
                        null, entry, false
                ));
            }
        }

        // 4. Populate existing containers placed directly inside the schematic
        if (lootPool != null) {
            for (ParsedStructureTemplate.ContainerMarker cm : template.getContainers()) {
                BlockVector wp = RotationMath.localToWorld(origin, cm.localPos(), rot);
                if (!placedLootCoords.add(wp)) continue;
                Block block = world.getBlockAt(wp.getBlockX(), wp.getBlockY(), wp.getBlockZ());
                if (VanillaLootPlacer.populateContainer(block, lootPool, random)) {
                    run.incrementTotalChests();
                }
            }
        }

        // 5. Fallback boss spawn in BOSS room if vanilla structure has no explicit boss marker
        if (entry.getRole() == RoomRole.BOSS && !bossMarkerFound && floor.getBossMobId() != null && !floor.getBossMobId().isBlank()) {
            Location center = findSafeSpawnInRoom(world, room);
            pendingMobs.add(new PendingMob(center, floor.getBossMobId(), entry, true));
        }
    }

    private void spawnQueuedMobs(List<PendingMob> pendingMobs, DungeonRun run, Random random) {
        FloorDefinition floor = run.getFloor();
        for (PendingMob pm : pendingMobs) {
            if (pm.boss()) {
                CustomMobDefinition bossDef = storage.getCustomMob(pm.explicitMobId());
                if (bossDef == null) bossDef = storage.getCustomMob(floor.getBossMobId());
                if (bossDef != null) {
                    LivingEntity spawned = MobSpawner.spawnMob(plugin, pm.location(), bossDef, floor, run.getRunId(), true);
                    if (spawned != null) {
                        run.incrementTotalMobs();
                        run.setBossSpawned(true);
                    }
                }
                continue;
            }

            if (random.nextDouble() > floor.getMobSpawnChance()) continue;

            if (pm.explicitMobId() != null && !pm.explicitMobId().isBlank()) {
                CustomMobDefinition def = storage.getCustomMob(pm.explicitMobId());
                if (def != null) {
                    LivingEntity spawned = MobSpawner.spawnMob(plugin, pm.location(), def, floor, run.getRunId(), false);
                    if (spawned != null) run.incrementTotalMobs();
                    continue;
                }
            }

            String poolId = pm.roomEntry().getCustomMobPoolId() != null
                    ? pm.roomEntry().getCustomMobPoolId()
                    : floor.getDefaultMobPoolId();
            MobPool pool = storage.getMobPool(poolId);
            MobPoolEntry poolEntry = MobSpawner.pickFromPool(pool, random);
            if (poolEntry == null) continue;
            CustomMobDefinition def = storage.getCustomMob(poolEntry.getMobId());
            if (def == null) continue;

            int count = poolEntry.getMinCount() + (poolEntry.getMaxCount() > poolEntry.getMinCount()
                    ? random.nextInt(poolEntry.getMaxCount() - poolEntry.getMinCount() + 1) : 0);
            for (int i = 0; i < count; i++) {
                Location jitter = pm.location().clone().add((random.nextDouble() - 0.5) * 1.2, 0.1, (random.nextDouble() - 0.5) * 1.2);
                LivingEntity spawned = MobSpawner.spawnMob(plugin, jitter, def, floor, run.getRunId(), false);
                if (spawned != null) run.incrementTotalMobs();
            }
        }
    }

    private void placeLootContainer(Block block, Material mat, BlockFace facing) {
        block.setType(mat, false);
        BlockData data = block.getBlockData();
        if (data instanceof Directional dir && facing != null && dir.getFaces().contains(facing)) {
            dir.setFacing(facing);
            block.setBlockData(dir, false);
        }
    }

    private void replaceWithFinalState(Block block, String finalState, StructureRotation rot) {
        if (finalState == null || finalState.isBlank() || finalState.equals("minecraft:air")) {
            block.setType(Material.AIR, false);
            return;
        }
        try {
            BlockData data = Bukkit.createBlockData(finalState);
            data.rotate(rot);
            block.setBlockData(data, false);
        } catch (IllegalArgumentException ignored) {
            block.setType(Material.AIR, false);
        }
    }

    private Location findSafeSpawnInRoom(World world, DungeonLayout.PlacedRoom room) {
        BoundingBoxInt b = room.getBounds();
        int cx = (b.minX() + b.maxX()) / 2;
        int cz = (b.minZ() + b.maxZ()) / 2;
        for (int y = b.minY() + 1; y <= b.maxY() - 2; y++) {
            Block floor = world.getBlockAt(cx, y - 1, cz);
            Block feet = world.getBlockAt(cx, y, cz);
            Block head = world.getBlockAt(cx, y + 1, cz);
            if (floor.getType().isSolid() && feet.isPassable() && head.isPassable()) {
                return new Location(world, cx + 0.5, y, cz + 0.5);
            }
        }
        return new Location(world, cx + 0.5, b.minY() + 2.0, cz + 0.5);
    }

    private static String extractExplicitId(String tag, String marker) {
        if (tag == null) return null;
        int idx = tag.toLowerCase(Locale.ROOT).indexOf(marker);
        if (idx < 0) return null;
        String id = tag.substring(idx + marker.length()).trim();
        return id.isEmpty() ? null : id;
    }

    private static boolean isInsideBounds(BoundingBoxInt inner, BoundingBoxInt outer) {
        return inner.minX() >= outer.minX() && inner.maxX() <= outer.maxX()
                && inner.minY() >= outer.minY() && inner.maxY() <= outer.maxY()
                && inner.minZ() >= outer.minZ() && inner.maxZ() <= outer.maxZ();
    }

    private static List<RoomEntry> filterByRoles(Set<RoomEntry> all, Set<RoomRole> roles) {
        List<RoomEntry> out = new ArrayList<>();
        for (RoomEntry e : all) {
            if (roles.contains(e.getRole())) out.add(e);
        }
        return out;
    }

    private static RoomEntry pickWeightedRoom(List<RoomEntry> list, Random random) {
        double total = 0.0;
        for (RoomEntry e : list) total += e.getWeight();
        double roll = random.nextDouble() * total;
        double acc = 0.0;
        for (RoomEntry e : list) {
            acc += e.getWeight();
            if (roll <= acc) return e;
        }
        return list.getLast();
    }

    private static List<RoomEntry> weightedShuffle(List<RoomEntry> list, Random random) {
        List<RoomEntry> pool = new ArrayList<>(list);
        List<RoomEntry> ordered = new ArrayList<>(list.size());
        while (!pool.isEmpty()) {
            RoomEntry picked = pickWeightedRoom(pool, random);
            ordered.add(picked);
            pool.remove(picked);
        }
        return ordered;
    }
}
