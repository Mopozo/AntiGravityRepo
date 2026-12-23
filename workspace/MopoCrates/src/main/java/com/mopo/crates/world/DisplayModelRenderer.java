package com.mopo.crates.world;

import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import com.mopo.crates.api.MopoCratesRegistry;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.CrateModelDef.ModelPart;
import com.mopo.crates.model.PlacedCrate;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Spawns, tracks, animates, and cleans up Display Entity crate models, holograms,
 * and Interaction hitboxes (zero resource pack required).
 */
public class DisplayModelRenderer {
    public static class SpawnedCrateInstance {
        public final PlacedCrate placed;
        public final Map<String, Display> partDisplays = new HashMap<>();
        public final Map<String, ModelPart> partDefs = new HashMap<>();
        public final List<Entity> allEntities = new ArrayList<>();
        public TextDisplay hologram;
        public Interaction interaction;
        public boolean hasManagedBlock = false;
        public Material managedBlockMaterial = null;
        public boolean baseHiddenForAnimation = false;

        public SpawnedCrateInstance(PlacedCrate placed) {
            this.placed = placed;
        }

        public void despawn() {
            for (Entity e : allEntities) {
                if (e != null && e.isValid()) {
                    e.remove();
                }
            }
            allEntities.clear();
            partDisplays.clear();
            partDefs.clear();
            hologram = null;
            interaction = null;
        }
    }

    private final JavaPlugin plugin;
    private final MopoCratesRegistry registry;
    private final NamespacedKey placedIdKey;
    private final NamespacedKey partIdKey;
    private final NamespacedKey previewKey;
    private final Map<String, SpawnedCrateInstance> spawned = new ConcurrentHashMap<>();
    private final Map<UUID, List<Entity>> playerModelPreviews = new ConcurrentHashMap<>();
    private final Set<UUID> activePreviewEntityIds = ConcurrentHashMap.newKeySet();
    private final Set<String> deferredCrateRespawns = ConcurrentHashMap.newKeySet();
    private final Set<String> deferredModelRespawns = ConcurrentHashMap.newKeySet();
    private Predicate<String> openingGuard = id -> false;
    private float displayViewRange = 0.5f;
    private double interactionWidth = 1.35;
    private double interactionHeight = 1.65;

    public DisplayModelRenderer(JavaPlugin plugin, MopoCratesRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.placedIdKey = Items.cachedKey(plugin, "placed_id");
        this.partIdKey = Items.cachedKey(plugin, "part_id");
        this.previewKey = Items.cachedKey(plugin, "preview_entity");
    }

    public void setOpeningGuard(Predicate<String> guard) {
        this.openingGuard = guard != null ? guard : id -> false;
    }

    public void updateHitbox(double width, double height) {
        updateDisplaySettings(this.displayViewRange, width, height);
    }

    public void updateDisplaySettings(float viewRange, double width, double height) {
        this.displayViewRange = Math.max(0.1f, Math.min(2.0f, viewRange));
        this.interactionWidth = Math.max(0.5, width);
        this.interactionHeight = Math.max(0.5, height);
    }

    public float displayViewRange() {
        return displayViewRange;
    }

    public NamespacedKey placedIdKey() {
        return placedIdKey;
    }

    public SpawnedCrateInstance getInstance(String placedId) {
        return placedId == null ? null : spawned.get(placedId);
    }

    public SpawnedCrateInstance getInstanceAtBlock(String worldName, int bx, int by, int bz) {
        if (worldName == null) return null;
        for (SpawnedCrateInstance inst : spawned.values()) {
            if (inst.placed.isAtBlock(worldName, bx, by, bz)) {
                return inst;
            }
        }
        return null;
    }

    public Map<String, SpawnedCrateInstance> allInstances() {
        return spawned;
    }

    public void spawnAllLoadedChunks() {
        despawnAll();
        Set<World> sweptWorlds = new HashSet<>();
        for (World w : Bukkit.getWorlds()) {
            purgeOrphanedEntities(w, null, null);
            sweptWorlds.add(w);
        }
        for (PlacedCrate p : registry.getPlacedCrates()) {
            World w = Bukkit.getWorld(p.worldName);
            if (w != null && w.isChunkLoaded(p.chunkX(), p.chunkZ())) {
                if (sweptWorlds.add(w)) purgeOrphanedEntities(w, null, null);
                spawnPlaced(p);
            }
        }
    }

    public void spawnForChunk(World world, int cx, int cz) {
        purgeOrphanedEntities(world, cx, cz);
        for (PlacedCrate p : registry.getPlacedCrates()) {
            if (p.worldName.equals(world.getName()) && p.chunkX() == cx && p.chunkZ() == cz) {
                if (!spawned.containsKey(p.id)) {
                    spawnPlaced(p);
                }
            }
        }
    }

    public void purgeOrphanedEntities(World world, Integer chunkX, Integer chunkZ) {
        if (world == null) return;
        Set<UUID> tracked = new HashSet<>(activePreviewEntityIds);
        for (SpawnedCrateInstance inst : spawned.values()) {
            for (Entity e : inst.allEntities) {
                if (e != null) tracked.add(e.getUniqueId());
            }
        }
        if (chunkX != null && chunkZ != null) {
            if (!world.isChunkLoaded(chunkX, chunkZ)) return;
            for (Entity e : world.getChunkAt(chunkX, chunkZ).getEntities()) {
                if (isOrphanCrateEntity(e, tracked)) {
                    e.remove();
                }
            }
        } else {
            for (Entity e : world.getEntitiesByClasses(Display.class, Interaction.class)) {
                if (isOrphanCrateEntity(e, tracked)) {
                    e.remove();
                }
            }
        }
    }

    private boolean isOrphanCrateEntity(Entity e, Set<UUID> tracked) {
        if (e == null || tracked.contains(e.getUniqueId())) return false;
        if (!(e instanceof Display) && !(e instanceof Interaction)) return false;
        var pdc = e.getPersistentDataContainer();
        return pdc.has(placedIdKey, PersistentDataType.STRING)
                || pdc.has(previewKey, PersistentDataType.BYTE);
    }

    public void despawnForChunk(World world, int cx, int cz) {
        for (PlacedCrate p : registry.getPlacedCrates()) {
            if (p.worldName.equals(world.getName()) && p.chunkX() == cx && p.chunkZ() == cz) {
                SpawnedCrateInstance inst = spawned.remove(p.id);
                if (inst != null) {
                    if (inst.baseHiddenForAnimation && inst.hasManagedBlock && inst.managedBlockMaterial != null) {
                        placeManagedBaseBlock(inst.placed, inst.managedBlockMaterial);
                    }
                    inst.despawn();
                }
            }
        }
    }

    public void despawnPlaced(String placedId) {
        SpawnedCrateInstance inst = spawned.remove(placedId);
        if (inst != null) {
            if (inst.baseHiddenForAnimation && inst.hasManagedBlock && inst.managedBlockMaterial != null) {
                placeManagedBaseBlock(inst.placed, inst.managedBlockMaterial);
            }
            inst.despawn();
        }
    }

    public void removePlacedPermanently(String placedId) {
        SpawnedCrateInstance inst = spawned.remove(placedId);
        if (inst != null) {
            if (inst.hasManagedBlock) {
                clearManagedBaseBlock(inst.placed);
            }
            inst.despawn();
        } else if (placedId != null) {
            PlacedCrate pc = registry.getPlacedCrate(placedId).orElse(null);
            if (pc != null) {
                CrateDefinition c = registry.getCrate(pc.crateId).orElse(null);
                CrateModelDef m = c != null ? registry.getModel(c.modelId).orElse(null) : null;
                if (m != null && m.baseBlockEnabled) {
                    clearManagedBaseBlock(pc);
                }
            }
        }
    }

    public void respawnByCrateId(String crateId) {
        if (crateId == null) return;
        for (PlacedCrate p : registry.getPlacedCrates()) {
            if (p.crateId.equalsIgnoreCase(crateId)) {
                if (openingGuard.test(p.id)) {
                    deferredCrateRespawns.add(p.id);
                    continue;
                }
                despawnPlaced(p.id);
                World w = Bukkit.getWorld(p.worldName);
                if (w != null && w.isChunkLoaded(p.chunkX(), p.chunkZ())) {
                    spawnPlaced(p);
                }
            }
        }
    }

    public void respawnByModelId(String modelId) {
        if (modelId == null) return;
        for (PlacedCrate p : registry.getPlacedCrates()) {
            CrateDefinition c = registry.getCrate(p.crateId).orElse(null);
            if (c != null && c.modelId.equalsIgnoreCase(modelId)) {
                if (openingGuard.test(p.id)) {
                    deferredModelRespawns.add(p.id);
                    continue;
                }
                despawnPlaced(p.id);
                World w = Bukkit.getWorld(p.worldName);
                if (w != null && w.isChunkLoaded(p.chunkX(), p.chunkZ())) {
                    spawnPlaced(p);
                }
            }
        }
    }

    public void flushDeferredRespawn(String placedId) {
        if (placedId == null) return;
        boolean crateDirty = deferredCrateRespawns.remove(placedId);
        boolean modelDirty = deferredModelRespawns.remove(placedId);
        if (!crateDirty && !modelDirty) return;
        if (openingGuard.test(placedId)) return;
        for (PlacedCrate p : registry.getPlacedCrates()) {
            if (p.id.equals(placedId)) {
                despawnPlaced(p.id);
                World w = Bukkit.getWorld(p.worldName);
                if (w != null && w.isChunkLoaded(p.chunkX(), p.chunkZ())) {
                    spawnPlaced(p);
                }
                break;
            }
        }
    }

    public SpawnedCrateInstance spawnPlaced(PlacedCrate placed) {
        SpawnedCrateInstance prevInst = spawned.get(placed.id);
        boolean hadManagedBlock = prevInst != null && prevInst.hasManagedBlock;
        despawnPlaced(placed.id);
        Location base = placed.toLocation();
        if (base == null || base.getWorld() == null) return null;
        purgeOrphanedEntities(base.getWorld(), placed.chunkX(), placed.chunkZ());
        CrateDefinition crate = registry.getCrate(placed.crateId).orElse(null);
        if (crate == null) return null;

        SpawnedCrateInstance inst = new SpawnedCrateInstance(placed);
        CrateModelDef model = registry.getModel(crate.modelId).orElse(null);
        boolean usesBaseBlock = model != null && model.baseBlockEnabled;
        if (usesBaseBlock) {
            Material blockMat = resolveMaterial(model.baseBlockMaterial, Material.CHEST);
            if (!blockMat.isBlock() || blockMat.isAir()) blockMat = Material.CHEST;
            placeManagedBaseBlock(placed, blockMat);
            inst.hasManagedBlock = true;
            inst.managedBlockMaterial = blockMat;
        } else if (hadManagedBlock) {
            clearManagedBaseBlock(placed);
        }

        if (model != null) {
            for (ModelPart part : model.parts) {
                if (part == null) continue;
                Display disp = spawnPartDisplay(base, part, placed.id, false);
                if (disp != null) {
                    inst.partDisplays.put(part.id, disp);
                    inst.partDefs.put(part.id, part);
                    inst.allEntities.add(disp);
                }
            }
        }

        TextDisplay holo = spawnHologram(base, crate, placed.id);
        if (holo != null) {
            inst.hologram = holo;
            inst.allEntities.add(holo);
        }

        if (!usesBaseBlock) {
            Interaction interaction = base.getWorld().spawn(base.clone(), Interaction.class, it -> {
                it.setPersistent(false);
                it.setInteractionWidth((float) interactionWidth);
                it.setInteractionHeight((float) interactionHeight);
                it.setResponsive(true);
                it.getPersistentDataContainer().set(placedIdKey, PersistentDataType.STRING, placed.id);
            });
            inst.interaction = interaction;
            inst.allEntities.add(interaction);
        }

        spawned.put(placed.id, inst);
        return inst;
    }

    private void placeManagedBaseBlock(PlacedCrate placed, Material blockMat) {
        Location base = placed.toLocation();
        if (base == null || base.getWorld() == null || blockMat == null || !blockMat.isBlock()) return;
        Block block = base.getWorld().getBlockAt(placed.blockX(), placed.blockY(), placed.blockZ());
        BlockData data = blockMat.createBlockData();
        if (data instanceof Directional dir) {
            BlockFace facing = yawToBlockFace(placed.yaw);
            if (dir.getFaces().contains(facing)) {
                dir.setFacing(facing);
            }
        }
        block.setBlockData(data, false);
    }

    private void clearManagedBaseBlock(PlacedCrate placed) {
        Location base = placed.toLocation();
        if (base == null || base.getWorld() == null) return;
        Block block = base.getWorld().getBlockAt(placed.blockX(), placed.blockY(), placed.blockZ());
        if (!block.getType().isAir()) {
            block.setType(Material.AIR, false);
        }
    }

    private static BlockFace yawToBlockFace(float yaw) {
        float norm = ((yaw % 360f) + 360f) % 360f;
        if (norm >= 45f && norm < 135f) return BlockFace.EAST;
        if (norm >= 135f && norm < 225f) return BlockFace.SOUTH;
        if (norm >= 225f && norm < 315f) return BlockFace.WEST;
        return BlockFace.NORTH;
    }

    public void hideBaseVisuals(SpawnedCrateInstance inst, boolean hideBaseBlock) {
        if (inst == null) return;
        inst.baseHiddenForAnimation = true;
        for (Display d : inst.partDisplays.values()) {
            if (d != null && d.isValid()) {
                d.remove();
            }
            inst.allEntities.remove(d);
        }
        inst.partDisplays.clear();
        hideHologram(inst);
        if (hideBaseBlock && inst.hasManagedBlock) {
            clearManagedBaseBlock(inst.placed);
        }
    }

    public void restoreBaseVisuals(SpawnedCrateInstance inst) {
        if (inst == null) return;
        inst.baseHiddenForAnimation = false;
        if (!spawned.containsKey(inst.placed.id)) return;
        Location base = inst.placed.toLocation();
        if (base == null || base.getWorld() == null) return;
        CrateDefinition crate = registry.getCrate(inst.placed.crateId).orElse(null);
        CrateModelDef model = crate != null ? registry.getModel(crate.modelId).orElse(null) : null;
        if (model != null && model.baseBlockEnabled) {
            Material blockMat = resolveMaterial(model.baseBlockMaterial, Material.CHEST);
            if (!blockMat.isBlock() || blockMat.isAir()) blockMat = Material.CHEST;
            placeManagedBaseBlock(inst.placed, blockMat);
            inst.hasManagedBlock = true;
            inst.managedBlockMaterial = blockMat;
        }
        for (Display d : inst.partDisplays.values()) {
            if (d != null && d.isValid()) d.remove();
            inst.allEntities.remove(d);
        }
        inst.partDisplays.clear();
        inst.partDefs.clear();
        if (model != null) {
            for (ModelPart part : model.parts) {
                if (part == null) continue;
                Display disp = spawnPartDisplay(base, part, inst.placed.id, false);
                if (disp != null) {
                    inst.partDisplays.put(part.id, disp);
                    inst.partDefs.put(part.id, part);
                    inst.allEntities.add(disp);
                }
            }
        }
        restoreHologram(inst);
    }

    private TextDisplay spawnHologram(Location base, CrateDefinition crate, String placedId) {
        if (base == null || base.getWorld() == null || crate == null) return null;
        if (!crate.hologramEnabled || crate.hologramLines == null || crate.hologramLines.isEmpty()) return null;
        Location holoLoc = base.clone().add(0, crate.hologramOffsetY, 0);
        return base.getWorld().spawn(holoLoc, TextDisplay.class, td -> {
            td.setPersistent(false);
            td.setBillboard(Display.Billboard.CENTER);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(false);
            td.setViewRange(displayViewRange);
            td.setDisplayWidth(2.6f);
            td.setDisplayHeight(1.4f);
            td.setShadowRadius(0f);
            td.setShadowStrength(0f);
            td.text(Messages.simpleComponent(String.join("\n", crate.hologramLines)));
            if (placedId != null) {
                td.getPersistentDataContainer().set(placedIdKey, PersistentDataType.STRING, placedId);
            }
        });
    }

    public void hideHologram(SpawnedCrateInstance inst) {
        if (inst == null || inst.hologram == null) return;
        if (inst.hologram.isValid()) {
            inst.hologram.remove();
        }
        inst.allEntities.remove(inst.hologram);
        inst.hologram = null;
    }

    public void restoreHologram(SpawnedCrateInstance inst) {
        if (inst == null || inst.hologram != null) return;
        if (!spawned.containsKey(inst.placed.id)) return;
        Location base = inst.placed.toLocation();
        CrateDefinition crate = registry.getCrate(inst.placed.crateId).orElse(null);
        TextDisplay holo = spawnHologram(base, crate, inst.placed.id);
        if (holo != null) {
            inst.hologram = holo;
            inst.allEntities.add(holo);
        }
    }

    public Display spawnPartDisplay(Location base, ModelPart part, String placedId, boolean isPreview) {
        World world = base.getWorld();
        if (world == null) return null;
        String type = part.type == null ? "BLOCK_DISPLAY" : part.type.toUpperCase(Locale.ROOT);
        Display display;

        if ("ITEM_DISPLAY".equals(type)) {
            Material mat = resolveMaterial(part.material, Material.DIAMOND);
            display = world.spawn(base.clone(), ItemDisplay.class, id -> {
                id.setItemStack(new ItemStack(mat));
                id.setItemDisplayTransform(resolveItemTransform(part.itemDisplayTransform));
            });
        } else if ("TEXT_DISPLAY".equals(type)) {
            display = world.spawn(base.clone(), TextDisplay.class, td -> {
                td.text(Messages.simpleComponent(part.text == null || part.text.isBlank() ? part.name : part.text));
                td.setShadowed(true);
            });
        } else {
            Material mat = resolveMaterial(part.material, Material.GOLD_BLOCK);
            if (!mat.isBlock()) mat = Material.GOLD_BLOCK;
            final Material blockMat = mat;
            display = world.spawn(base.clone(), BlockDisplay.class, bd -> bd.setBlock(blockMat.createBlockData()));
        }

        display.setPersistent(false);
        display.setBillboard(resolveBillboard(part.billboard));
        display.setBrightness(new Display.Brightness(part.brightnessBlock, part.brightnessSky));
        display.setInterpolationDuration(part.interpolationDuration);
        display.setInterpolationDelay(0);
        display.setViewRange(displayViewRange);
        display.setDisplayWidth(2.2f);
        display.setDisplayHeight(2.6f);
        display.setShadowRadius(0f);
        display.setShadowStrength(0f);

        if (part.glowing) {
            display.setGlowing(true);
            Color glow = EffectPlayer.parseHexColor(part.glowColorHex);
            display.setGlowColorOverride(glow);
        }

        if (placedId != null) {
            display.getPersistentDataContainer().set(placedIdKey, PersistentDataType.STRING, placedId);
        }
        display.getPersistentDataContainer().set(partIdKey, PersistentDataType.STRING, part.id);
        if (isPreview) {
            display.getPersistentDataContainer().set(previewKey, PersistentDataType.BYTE, (byte) 1);
        }

        display.setTransformation(buildBaseTransformation(part, type));
        return display;
    }

    public static Transformation buildBaseTransformation(ModelPart part, String type) {
        boolean isBlock = "BLOCK_DISPLAY".equals(type);
        Quaternionf rot = new Quaternionf().rotateXYZ(
                (float) Math.toRadians(part.rotX),
                (float) Math.toRadians(part.rotY),
                (float) Math.toRadians(part.rotZ)
        );
        Vector3f scale = new Vector3f((float) part.scaleX, (float) part.scaleY, (float) part.scaleZ);
        float tx = (float) part.x;
        float ty = (float) part.y;
        float tz = (float) part.z;
        if (isBlock) {
            Vector3f shift = new Vector3f(-(float) part.scaleX * 0.5f, 0f, -(float) part.scaleZ * 0.5f).rotate(rot);
            tx += shift.x;
            ty += shift.y;
            tz += shift.z;
        }
        return new Transformation(new Vector3f(tx, ty, tz), rot, scale, new Quaternionf());
    }

    public void applyKeyframeTransform(Display display, ModelPart part,
                                       double ox, double oy, double oz,
                                       double rx, double ry, double rz,
                                       double scaleMult, int interpTicks) {
        applyKeyframeTransform(display, part, ox, oy, oz, rx, ry, rz, scaleMult, interpTicks, false);
    }

    public void applyKeyframeTransform(Display display, ModelPart part,
                                       double ox, double oy, double oz,
                                       double rx, double ry, double rz,
                                       double scaleMult, int interpTicks,
                                       boolean wholeModelPivot) {
        if (display == null || !display.isValid() || part == null) return;
        String type = part.type == null ? "BLOCK_DISPLAY" : part.type.toUpperCase(Locale.ROOT);
        boolean isBlock = "BLOCK_DISPLAY".equals(type);
        float sx = (float) (part.scaleX * scaleMult);
        float sy = (float) (part.scaleY * scaleMult);
        float sz = (float) (part.scaleZ * scaleMult);

        Quaternionf finalRot;
        float tx;
        float ty;
        float tz;
        if (wholeModelPivot) {
            Quaternionf partRot = new Quaternionf().rotateXYZ(
                    (float) Math.toRadians(part.rotX),
                    (float) Math.toRadians(part.rotY),
                    (float) Math.toRadians(part.rotZ)
            );
            Quaternionf kfRot = new Quaternionf().rotateXYZ(
                    (float) Math.toRadians(rx),
                    (float) Math.toRadians(ry),
                    (float) Math.toRadians(rz)
            );
            Vector3f pos = new Vector3f(
                    (float) (part.x * scaleMult),
                    (float) (part.y * scaleMult),
                    (float) (part.z * scaleMult)
            ).rotate(kfRot);
            finalRot = new Quaternionf(kfRot).mul(partRot);
            Vector3f shift = isBlock
                    ? new Vector3f(-sx * 0.5f, 0f, -sz * 0.5f).rotate(finalRot)
                    : new Vector3f();
            tx = pos.x + (float) ox + shift.x;
            ty = pos.y + (float) oy + shift.y;
            tz = pos.z + (float) oz + shift.z;
        } else {
            finalRot = new Quaternionf().rotateXYZ(
                    (float) Math.toRadians(part.rotX + rx),
                    (float) Math.toRadians(part.rotY + ry),
                    (float) Math.toRadians(part.rotZ + rz)
            );
            Vector3f shift = isBlock
                    ? new Vector3f(-sx * 0.5f, 0f, -sz * 0.5f).rotate(finalRot)
                    : new Vector3f();
            tx = (float) (part.x + ox) + shift.x;
            ty = (float) (part.y + oy) + shift.y;
            tz = (float) (part.z + oz) + shift.z;
        }

        display.setInterpolationDuration(Math.max(1, interpTicks));
        display.setInterpolationDelay(0);
        display.setTransformation(new Transformation(new Vector3f(tx, ty, tz), finalRot, new Vector3f(sx, sy, sz), new Quaternionf()));
    }

    public void applyCompositeKeyframeTransform(Display display, ModelPart part,
                                                double partOx, double partOy, double partOz,
                                                double partRx, double partRy, double partRz, double partScale,
                                                double wholeOx, double wholeOy, double wholeOz,
                                                double wholeRx, double wholeRy, double wholeRz, double wholeScale,
                                                int interpTicks) {
        if (display == null || !display.isValid() || part == null) return;
        String type = part.type == null ? "BLOCK_DISPLAY" : part.type.toUpperCase(Locale.ROOT);
        boolean isBlock = "BLOCK_DISPLAY".equals(type);

        float localSx = (float) (part.scaleX * partScale);
        float localSy = (float) (part.scaleY * partScale);
        float localSz = (float) (part.scaleZ * partScale);
        float finalSx = (float) (localSx * wholeScale);
        float finalSy = (float) (localSy * wholeScale);
        float finalSz = (float) (localSz * wholeScale);

        Quaternionf localRot = new Quaternionf().rotateXYZ(
                (float) Math.toRadians(part.rotX + partRx),
                (float) Math.toRadians(part.rotY + partRy),
                (float) Math.toRadians(part.rotZ + partRz)
        );
        Quaternionf wholeRot = new Quaternionf().rotateXYZ(
                (float) Math.toRadians(wholeRx),
                (float) Math.toRadians(wholeRy),
                (float) Math.toRadians(wholeRz)
        );
        Quaternionf finalRot = new Quaternionf(wholeRot).mul(localRot);

        Vector3f pos = new Vector3f(
                (float) ((part.x + partOx) * wholeScale),
                (float) ((part.y + partOy) * wholeScale),
                (float) ((part.z + partOz) * wholeScale)
        ).rotate(wholeRot);

        Vector3f shift = isBlock
                ? new Vector3f(-finalSx * 0.5f, 0f, -finalSz * 0.5f).rotate(finalRot)
                : new Vector3f();

        float tx = pos.x + (float) wholeOx + shift.x;
        float ty = pos.y + (float) wholeOy + shift.y;
        float tz = pos.z + (float) wholeOz + shift.z;

        display.setInterpolationDuration(Math.max(1, interpTicks));
        display.setInterpolationDelay(0);
        display.setTransformation(new Transformation(new Vector3f(tx, ty, tz), finalRot, new Vector3f(finalSx, finalSy, finalSz), new Quaternionf()));
    }

    public void resetPartTransform(Display display, ModelPart part) {
        if (display == null || !display.isValid() || part == null) return;
        String type = part.type == null ? "BLOCK_DISPLAY" : part.type.toUpperCase(Locale.ROOT);
        display.setInterpolationDuration(3);
        display.setInterpolationDelay(0);
        display.setTransformation(buildBaseTransformation(part, type));
    }

    public void trackPreviewEntity(Entity entity) {
        if (entity != null) activePreviewEntityIds.add(entity.getUniqueId());
    }

    public void untrackPreviewEntity(Entity entity) {
        if (entity != null) activePreviewEntityIds.remove(entity.getUniqueId());
    }

    public void clearPlayerModelPreview(UUID playerId) {
        if (playerId == null) return;
        List<Entity> prev = playerModelPreviews.remove(playerId);
        if (prev == null) return;
        for (Entity e : prev) {
            if (e != null) {
                activePreviewEntityIds.remove(e.getUniqueId());
                if (e.isValid()) e.remove();
            }
        }
    }

    public List<Entity> spawnPreview(Player viewer, CrateModelDef model, Location base, int durationTicks) {
        List<Entity> list = new ArrayList<>();
        if (model == null || base == null || base.getWorld() == null) return list;
        UUID ownerId = viewer != null ? viewer.getUniqueId() : null;
        if (ownerId != null) {
            clearPlayerModelPreview(ownerId);
        }
        if (model.baseBlockEnabled) {
            ModelPart basePart = ModelPart.block("base_block", "Base Block", model.baseBlockMaterial, 0, 0, 0, 1, 1, 1);
            Display bd = spawnPartDisplay(base, basePart, "preview_" + UUID.randomUUID(), true);
            if (bd != null) {
                list.add(bd);
                activePreviewEntityIds.add(bd.getUniqueId());
            }
        }
        for (ModelPart part : model.parts) {
            if (part == null) continue;
            Display d = spawnPartDisplay(base, part, "preview_" + UUID.randomUUID(), true);
            if (d != null) {
                list.add(d);
                activePreviewEntityIds.add(d.getUniqueId());
            }
        }
        if (ownerId != null) {
            playerModelPreviews.put(ownerId, list);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Entity e : list) {
                if (e != null) {
                    activePreviewEntityIds.remove(e.getUniqueId());
                    if (e.isValid()) e.remove();
                }
            }
            if (ownerId != null) {
                playerModelPreviews.remove(ownerId, list);
            }
        }, Math.max(20, durationTicks));
        return list;
    }

    public void despawnAll() {
        for (SpawnedCrateInstance inst : spawned.values()) {
            inst.despawn();
        }
        spawned.clear();
        for (List<Entity> list : playerModelPreviews.values()) {
            for (Entity e : list) {
                if (e != null) {
                    activePreviewEntityIds.remove(e.getUniqueId());
                    if (e.isValid()) e.remove();
                }
            }
        }
        playerModelPreviews.clear();
        activePreviewEntityIds.clear();
        deferredCrateRespawns.clear();
        deferredModelRespawns.clear();
    }

    private static Material resolveMaterial(String raw, Material fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().toUpperCase(Locale.ROOT).replace("MINECRAFT:", "");
        Material m = Material.matchMaterial(clean);
        return m == null ? fallback : m;
    }

    private static Display.Billboard resolveBillboard(String raw) {
        if (raw == null) return Display.Billboard.FIXED;
        try {
            return Display.Billboard.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Display.Billboard.FIXED;
        }
    }

    private static ItemDisplay.ItemDisplayTransform resolveItemTransform(String raw) {
        if (raw == null) return ItemDisplay.ItemDisplayTransform.FIXED;
        try {
            return ItemDisplay.ItemDisplayTransform.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ItemDisplay.ItemDisplayTransform.FIXED;
        }
    }
}
