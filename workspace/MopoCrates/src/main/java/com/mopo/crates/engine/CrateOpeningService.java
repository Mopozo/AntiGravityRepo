package com.mopo.crates.engine;

import agent.agentLib.items.CreateItem;
import agent.agentLib.items.Items;
import agent.agentLib.messages.Messages;
import com.mopo.crates.api.CustomAnimationPlayer;
import com.mopo.crates.api.MopoCratesRegistry;
import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateAnimationDef.AnimationKeyframe;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.CrateModelDef.ModelPart;
import com.mopo.crates.model.CrateReward;
import com.mopo.crates.model.KeyMode;
import com.mopo.crates.model.PlacedCrate;
import com.mopo.crates.storage.PlayerKeyStorage;
import com.mopo.crates.world.DisplayModelRenderer;
import com.mopo.crates.world.DisplayModelRenderer.SpawnedCrateInstance;
import com.mopo.crates.world.EffectPlayer;
import com.mopo.crates.world.SoundHook;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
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
import java.util.concurrent.ThreadLocalRandom;

/**
 * Handles crate key validation, RNG reward rolling, pooled idle effects + active opening animations,
 * reward display popups, and guaranteed reward delivery on shutdown.
 */
public class CrateOpeningService {
    public static final String KEY_PDC = "key_crate";

    private static final class ActiveAnimPreview {
        final BukkitTask task;
        final List<Entity> entities;

        ActiveAnimPreview(BukkitTask task, List<Entity> entities) {
            this.task = task;
            this.entities = entities;
        }
    }

    private static class RunningOpening {
        final Player player;
        final CrateDefinition crate;
        final CrateReward reward;
        final CrateAnimationDef anim;
        final Location baseLoc;
        final SpawnedCrateInstance instance;
        final String animatingPlacedId;
        final String lockId;
        final CustomAnimationPlayer customPlayer;
        final Set<Integer> firedKeyframes = new HashSet<>();
        final Map<String, double[]> lastPartPose = new HashMap<>();
        final Map<String, Display> animDisplays = new HashMap<>();
        final Map<String, ModelPart> animPartDefs = new HashMap<>();
        int elapsed = 0;
        boolean revealed = false;
        boolean completed = false;
        double rewardBaseY = 2.05;
        ItemDisplay rewardDisplay;
        TextDisplay rewardLabel;

        RunningOpening(Player player, CrateDefinition crate, CrateReward reward, CrateAnimationDef anim,
                       Location baseLoc, SpawnedCrateInstance instance, String animatingPlacedId, String lockId,
                       CustomAnimationPlayer customPlayer) {
            this.player = player;
            this.crate = crate;
            this.reward = reward;
            this.anim = anim;
            this.baseLoc = baseLoc;
            this.instance = instance;
            this.animatingPlacedId = animatingPlacedId;
            this.lockId = lockId;
            this.customPlayer = customPlayer;
        }

        void cleanupVisuals(DisplayModelRenderer renderer) {
            if (rewardDisplay != null && rewardDisplay.isValid()) rewardDisplay.remove();
            if (rewardLabel != null && rewardLabel.isValid()) rewardLabel.remove();
            rewardDisplay = null;
            rewardLabel = null;
            for (Display d : animDisplays.values()) {
                if (d != null) {
                    renderer.untrackPreviewEntity(d);
                    if (d.isValid()) d.remove();
                }
            }
            animDisplays.clear();
            animPartDefs.clear();
            lastPartPose.clear();
            if (instance != null) {
                renderer.restoreBaseVisuals(instance);
            }
        }
    }

    private final JavaPlugin plugin;
    private final MopoCratesRegistry registry;
    private final PlayerKeyStorage keyStorage;
    private final DisplayModelRenderer renderer;
    private final EffectPlayer effectPlayer;

    private final Set<String> lockedPlacedIds = ConcurrentHashMap.newKeySet();
    private final Set<String> animatingPlacedIds = ConcurrentHashMap.newKeySet();
    private final List<RunningOpening> activeOpenings = new ArrayList<>();
    private final Map<UUID, ActiveAnimPreview> activeAnimPreviews = new ConcurrentHashMap<>();
    private BukkitRunnable tickerTask;
    private int globalTick = 0;
    private int idleTickInterval = 4;

    public CrateOpeningService(JavaPlugin plugin, MopoCratesRegistry registry, PlayerKeyStorage keyStorage,
                               DisplayModelRenderer renderer, EffectPlayer effectPlayer) {
        this.plugin = plugin;
        this.registry = registry;
        this.keyStorage = keyStorage;
        this.renderer = renderer;
        this.effectPlayer = effectPlayer;
    }

    public void setIdleTickInterval(int ticks) {
        this.idleTickInterval = Math.max(2, Math.min(40, ticks));
    }

    public boolean isPlacedAnimating(String placedId) {
        return placedId != null && (animatingPlacedIds.contains(placedId) || lockedPlacedIds.contains(placedId));
    }

    public void startTicker() {
        stopTicker();
        tickerTask = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        };
        tickerTask.runTaskTimer(plugin, 2L, 2L);
    }

    public void stopTicker() {
        if (tickerTask != null) {
            tickerTask.cancel();
            tickerTask = null;
        }
    }

    private void tick() {
        globalTick += 2;
        effectPlayer.beginTickBudget();

        // 1. Active opening animations FIRST so they get priority particle budget
        List<RunningOpening> finished = new ArrayList<>();
        synchronized (activeOpenings) {
            for (RunningOpening op : activeOpenings) {
                if (op.completed) {
                    finished.add(op);
                    continue;
                }
                op.elapsed += 2;

                if (op.customPlayer != null) {
                    boolean done = op.customPlayer.tick(
                            op.player, op.crate, op.reward, op.baseLoc, op.animDisplays, op.elapsed,
                            () -> triggerReveal(op),
                            () -> finalizeOpening(op)
                    );
                    if (done && !op.completed) {
                        finalizeOpening(op);
                        finished.add(op);
                    }
                    continue;
                }

                // Standard + composite keyframe timeline animation
                if (op.crate.openEffectId != null && !op.crate.openEffectId.isBlank() && op.elapsed < op.anim.revealTick) {
                    effectPlayer.playEffectTick(op.crate.openEffectId, op.baseLoc, op.elapsed, 2, false, op.player, false);
                }

                applyTimeline(op);

                if (!op.revealed && op.elapsed >= op.anim.revealTick) {
                    triggerReveal(op);
                }

                if (op.rewardDisplay != null && op.rewardDisplay.isValid() && (op.elapsed % 4 == 0)) {
                    float spin = (float) Math.toRadians(op.elapsed * 16.0);
                    float bobY = (float) (op.rewardBaseY + Math.sin(op.elapsed * 0.2) * 0.08);
                    op.rewardDisplay.setInterpolationDuration(4);
                    op.rewardDisplay.setInterpolationDelay(0);
                    op.rewardDisplay.setTransformation(new Transformation(
                            new Vector3f(0f, bobY, 0f),
                            new Quaternionf().rotateY(spin),
                            new Vector3f(0.65f, 0.65f, 0.65f),
                            new Quaternionf()
                    ));
                }

                if (op.elapsed >= op.anim.durationTicks) {
                    finalizeOpening(op);
                    finished.add(op);
                }
            }
            activeOpenings.removeAll(finished);
        }

        // 2. Idle effects on spawned placed crates (throttled to idleTickInterval)
        if ((globalTick % idleTickInterval) == 0) {
            for (SpawnedCrateInstance inst : renderer.allInstances().values()) {
                if (animatingPlacedIds.contains(inst.placed.id) || lockedPlacedIds.contains(inst.placed.id)) continue;
                CrateDefinition crate = registry.getCrate(inst.placed.crateId).orElse(null);
                if (crate == null || crate.idleEffectId == null || crate.idleEffectId.isBlank()) continue;
                Location loc = inst.placed.toLocation();
                if (loc != null) {
                    effectPlayer.playEffectTick(crate.idleEffectId, loc, globalTick, idleTickInterval, false, null, true);
                }
            }
        }
    }

    private void applyTimeline(RunningOpening op) {
        CrateAnimationDef anim = op.anim;
        if (anim.keyframes == null || anim.keyframes.isEmpty()) return;

        // Fire one-shot keyframe events (effect/sound)
        for (int i = 0; i < anim.keyframes.size(); i++) {
            AnimationKeyframe kf = anim.keyframes.get(i);
            if (kf.tick <= op.elapsed && op.firedKeyframes.add(i)) {
                if (kf.triggerEffectId != null && !kf.triggerEffectId.isBlank()) {
                    effectPlayer.playEffectBurst(kf.triggerEffectId, op.baseLoc, op.player);
                }
                if (kf.soundId != null && !kf.soundId.isBlank()) {
                    SoundHook.play(op.baseLoc, kf.soundId, kf.volume, kf.pitch, 28.0, null);
                }
            }
        }

        if (op.animDisplays.isEmpty()) return;

        for (Map.Entry<String, Display> entry : op.animDisplays.entrySet()) {
            String key = entry.getKey();
            Display display = entry.getValue();
            ModelPart def = op.animPartDefs.get(key);
            if (def == null) continue;

            double[] pose = evaluateCompositeTransform(anim, def.id, op.elapsed);
            if (pose == null) continue;
            double[] prevPose = op.lastPartPose.get(key);
            if (prevPose != null && poseAlmostEquals(prevPose, pose)) continue;
            op.lastPartPose.put(key, pose);

            renderer.applyCompositeKeyframeTransform(
                    display, def,
                    pose[0], pose[1], pose[2], pose[3], pose[4], pose[5], pose[6],
                    pose[7], pose[8], pose[9], pose[10], pose[11], pose[12], pose[13],
                    2
            );
        }
    }

    private double computeRevealHeight(RunningOpening op) {
        if (op.animPartDefs.isEmpty()) return 2.05;
        double peakY = 1.45;
        int revealTick = op.anim.revealTick;
        for (ModelPart part : op.animPartDefs.values()) {
            if (part == null) continue;
            double[] pose = evaluateCompositeTransform(op.anim, part.id, revealTick);
            double localY = part.y + (pose != null ? pose[1] : 0.0);
            double localTop = localY + part.scaleY * (pose != null ? pose[6] : 1.0);
            double wholeOy = pose != null ? pose[8] : 0.0;
            double wholeScale = pose != null ? pose[13] : 1.0;
            double worldTop = localTop * wholeScale + wholeOy;
            if (worldTop > peakY) peakY = worldTop;
        }
        return Math.max(1.95, Math.min(3.6, peakY + 0.45));
    }

    private void triggerReveal(RunningOpening op) {
        if (op.revealed) return;
        op.revealed = true;
        if (op.crate.winEffectId != null && !op.crate.winEffectId.isBlank()) {
            effectPlayer.playEffectBurst(op.crate.winEffectId, op.baseLoc, op.player);
        }
        if (op.anim.showRewardHologram && op.baseLoc.getWorld() != null) {
            op.rewardBaseY = computeRevealHeight(op);
            float viewRange = renderer.displayViewRange();
            ItemStack item = buildRewardItem(op.reward);
            op.rewardDisplay = op.baseLoc.getWorld().spawn(op.baseLoc.clone(), ItemDisplay.class, id -> {
                id.setPersistent(false);
                id.setItemStack(item);
                id.setBillboard(Display.Billboard.CENTER);
                id.setGlowing(true);
                id.setGlowColorOverride(EffectPlayer.parseHexColor(op.reward.rarityColor));
                id.setViewRange(viewRange);
                id.setDisplayWidth(1.6f);
                id.setDisplayHeight(1.6f);
                id.setShadowRadius(0f);
                id.setShadowStrength(0f);
                id.setTransformation(new Transformation(
                        new Vector3f(0f, (float) op.rewardBaseY, 0f),
                        new Quaternionf(),
                        new Vector3f(0.65f, 0.65f, 0.65f),
                        new Quaternionf()
                ));
            });
            op.rewardLabel = op.baseLoc.getWorld().spawn(op.baseLoc.clone().add(0, op.rewardBaseY + 0.58, 0), TextDisplay.class, td -> {
                td.setPersistent(false);
                td.setBillboard(Display.Billboard.CENTER);
                td.setShadowed(true);
                td.setViewRange(viewRange);
                td.setDisplayWidth(2.6f);
                td.setDisplayHeight(1.0f);
                td.setShadowRadius(0f);
                td.setShadowStrength(0f);
                td.text(Messages.simpleComponent(op.reward.displayName + " <gray>x" + Math.max(1, op.reward.amount)));
            });
        }
    }

    private void finalizeOpening(RunningOpening op) {
        if (op.completed) return;
        op.completed = true;
        op.cleanupVisuals(renderer);
        if (op.animatingPlacedId != null) {
            animatingPlacedIds.remove(op.animatingPlacedId);
        }
        if (op.lockId != null) lockedPlacedIds.remove(op.lockId);
        if (op.animatingPlacedId != null) {
            renderer.flushDeferredRespawn(op.animatingPlacedId);
        }
        deliverReward(op.player, op.crate, op.reward);
    }

    public boolean tryOpenCrate(Player player, CrateDefinition crate, SpawnedCrateInstance instance, boolean freeOverride) {
        if (player == null || crate == null) return false;
        if (crate.permission != null && !crate.permission.isBlank() && !player.hasPermission(crate.permission)) {
            Messages.send(player, "<red>You don't have permission to open " + crate.displayName + "<red>.");
            return false;
        }
        if (crate.rewards == null || crate.rewards.isEmpty()) {
            Messages.send(player, "<red>This crate has no rewards configured yet!");
            return false;
        }
        if (instance != null && lockedPlacedIds.contains(instance.placed.id)) {
            Messages.send(player, "<yellow>This crate is currently opening. Please wait!");
            return false;
        }

        CrateAnimationDef anim = registry.getAnimation(crate.animationId).orElseGet(() ->
                new CrateAnimationDef("fallback", "Default", "", "CUSTOM_TIMELINE", 50, 32));
        boolean alreadyAnimating = instance != null && animatingPlacedIds.contains(instance.placed.id);
        if (alreadyAnimating && anim.lockCrateWhileOpening) {
            Messages.send(player, "<yellow>This crate is currently opening. Please wait!");
            return false;
        }

        if (!freeOverride) {
            if (crate.cooldownSeconds > 0) {
                long rem = keyStorage.getRemainingCooldownSeconds(player.getUniqueId(), crate.id);
                if (rem > 0) {
                    Messages.send(player, "<red>Wait <yellow>" + rem + "s <red>before opening " + crate.displayName + "<red> again.");
                    return false;
                }
            }
            if (!consumeKey(player, crate)) {
                Messages.send(player, "<red>You need a " + crate.keyDisplayName + " <red>to open " + crate.displayName + "<red>!");
                return false;
            }
            if (crate.cooldownSeconds > 0) {
                keyStorage.setCooldown(player.getUniqueId(), crate.id, crate.cooldownSeconds);
            }
        }

        CrateReward reward = rollReward(crate);
        CustomAnimationPlayer custom = registry.getCustomAnimation(crate.animationId);
        CrateModelDef model = registry.getModel(crate.modelId).orElse(null);

        SpawnedCrateInstance instanceForOpening = instance;
        String animatingId = null;
        String lockId = null;
        Location baseLoc;

        if (instance != null) {
            if (alreadyAnimating) {
                // Non-locked concurrent opening: run detached at a clear offset so entities never overlap
                instanceForOpening = null;
                baseLoc = findClearPreviewLocation(player, instance.placed.toLocation().clone().add(1.8, 0, 0));
            } else {
                animatingId = instance.placed.id;
                animatingPlacedIds.add(animatingId);
                if (anim.lockCrateWhileOpening) {
                    lockId = animatingId;
                    lockedPlacedIds.add(lockId);
                }
                boolean animateBase = model != null && model.baseBlockEnabled && model.animateBaseBlock;
                renderer.hideBaseVisuals(instance, animateBase);
                baseLoc = instance.placed.toLocation();
            }
        } else {
            baseLoc = player.getLocation().clone().add(player.getLocation().getDirection().setY(0).normalize().multiply(2.0));
        }
        if (baseLoc == null) baseLoc = player.getLocation();

        if (crate.openEffectId != null && !crate.openEffectId.isBlank()) {
            effectPlayer.playEffectBurst(crate.openEffectId, baseLoc, player);
        }

        RunningOpening op = new RunningOpening(player, crate, reward, anim, baseLoc, instanceForOpening, animatingId, lockId, custom);
        if (model != null && baseLoc.getWorld() != null) {
            if (model.baseBlockEnabled && model.animateBaseBlock) {
                ModelPart basePart = ModelPart.block("base_block", "Base Block", model.baseBlockMaterial, 0, 0, 0, 1, 1, 1);
                Display bd = renderer.spawnPartDisplay(baseLoc, basePart, "opening_" + UUID.randomUUID(), true);
                if (bd != null) {
                    op.animDisplays.put("base_block", bd);
                    op.animPartDefs.put("base_block", basePart);
                    renderer.trackPreviewEntity(bd);
                }
            }
            if (model.parts != null) {
                int idx = 0;
                for (ModelPart part : model.parts) {
                    if (part == null) continue;
                    Display d = renderer.spawnPartDisplay(baseLoc, part, "opening_" + UUID.randomUUID(), true);
                    if (d != null) {
                        String mapKey = op.animDisplays.containsKey(part.id) ? (part.id + "#" + idx) : part.id;
                        op.animDisplays.put(mapKey, d);
                        op.animPartDefs.put(mapKey, part);
                        renderer.trackPreviewEntity(d);
                    }
                    idx++;
                }
            }
        }
        synchronized (activeOpenings) {
            activeOpenings.add(op);
        }
        return true;
    }

    public void cancelAnimPreview(UUID playerId) {
        if (playerId == null) return;
        ActiveAnimPreview prev = activeAnimPreviews.remove(playerId);
        if (prev == null) return;
        try {
            prev.task.cancel();
        } catch (Throwable ignored) {
        }
        for (Entity e : prev.entities) {
            if (e != null) {
                renderer.untrackPreviewEntity(e);
                if (e.isValid()) e.remove();
            }
        }
    }

    private Location findClearPreviewLocation(Player player, Location raw) {
        if (raw == null || raw.getWorld() == null) return raw;
        Location candidate = raw.clone();
        org.bukkit.util.Vector right = player.getLocation().getDirection().setY(0);
        if (right.lengthSquared() < 1e-4) right.setX(1);
        else right.normalize();
        right = new org.bukkit.util.Vector(-right.getZ(), 0, right.getX());

        for (int attempt = 0; attempt < 5; attempt++) {
            boolean overlaps = false;
            for (PlacedCrate pc : registry.getPlacedCrates()) {
                if (!raw.getWorld().getName().equals(pc.worldName)) continue;
                double dx = pc.x - candidate.getX();
                double dz = pc.z - candidate.getZ();
                if (dx * dx + dz * dz < 1.8 * 1.8) {
                    overlaps = true;
                    break;
                }
            }
            if (!overlaps) return candidate;
            double shift = ((attempt / 2) + 1) * 2.2 * (attempt % 2 == 0 ? 1.0 : -1.0);
            candidate = raw.clone().add(right.getX() * shift, 0, right.getZ() * shift);
        }
        return candidate;
    }

    public void previewAnimation(Player player, String modelId, String animationId, Location baseLoc) {
        CrateModelDef model = registry.getModel(modelId).orElse(null);
        CrateAnimationDef anim = registry.getAnimation(animationId).orElse(null);
        if (anim == null || baseLoc == null || baseLoc.getWorld() == null) return;

        UUID ownerId = player != null ? player.getUniqueId() : null;
        if (ownerId != null) {
            cancelAnimPreview(ownerId);
        }
        Location spawnLoc = player != null ? findClearPreviewLocation(player, baseLoc) : baseLoc.clone();

        Map<String, Display> partDisplays = new HashMap<>();
        Map<String, ModelPart> partDefs = new HashMap<>();
        List<Entity> spawnedPreview = new ArrayList<>();
        if (model != null) {
            if (model.baseBlockEnabled) {
                ModelPart basePart = ModelPart.block("base_block", "Base Block", model.baseBlockMaterial, 0, 0, 0, 1, 1, 1);
                Display bd = renderer.spawnPartDisplay(spawnLoc, basePart, "anim_preview", true);
                if (bd != null) {
                    if (model.animateBaseBlock) {
                        partDisplays.put("base_block", bd);
                        partDefs.put("base_block", basePart);
                    }
                    spawnedPreview.add(bd);
                    renderer.trackPreviewEntity(bd);
                }
            }
            for (ModelPart p : model.parts) {
                Display d = renderer.spawnPartDisplay(spawnLoc, p, "anim_preview", true);
                if (d != null) {
                    partDisplays.put(p.id, d);
                    partDefs.put(p.id, p);
                    spawnedPreview.add(d);
                    renderer.trackPreviewEntity(d);
                }
            }
        }

        final Map<String, double[]> lastPose = new HashMap<>();
        BukkitTask task = new BukkitRunnable() {
            int elapsed = 0;
            final Set<Integer> fired = new HashSet<>();

            @Override
            public void run() {
                elapsed += 2;
                for (int i = 0; i < anim.keyframes.size(); i++) {
                    AnimationKeyframe kf = anim.keyframes.get(i);
                    if (kf.tick <= elapsed && fired.add(i)) {
                        if (kf.triggerEffectId != null && !kf.triggerEffectId.isBlank()) {
                            effectPlayer.playEffectBurst(kf.triggerEffectId, spawnLoc, player);
                        }
                        if (kf.soundId != null && !kf.soundId.isBlank() && player != null) {
                            SoundHook.play(spawnLoc, kf.soundId, kf.volume, kf.pitch, 24.0, List.of(player));
                        }
                    }
                }
                for (Map.Entry<String, Display> entry : partDisplays.entrySet()) {
                    String partId = entry.getKey();
                    ModelPart def = partDefs.get(partId);
                    if (def == null) continue;
                    double[] pose = evaluateCompositeTransform(anim, partId, elapsed);
                    if (pose == null) continue;
                    double[] prevPose = lastPose.get(partId);
                    if (prevPose != null && poseAlmostEquals(prevPose, pose)) continue;
                    lastPose.put(partId, pose);
                    renderer.applyCompositeKeyframeTransform(
                            entry.getValue(), def,
                            pose[0], pose[1], pose[2], pose[3], pose[4], pose[5], pose[6],
                            pose[7], pose[8], pose[9], pose[10], pose[11], pose[12], pose[13],
                            2
                    );
                }
                if (elapsed >= anim.durationTicks + 20) {
                    for (Entity e : spawnedPreview) {
                        if (e != null) {
                            renderer.untrackPreviewEntity(e);
                            if (e.isValid()) e.remove();
                        }
                    }
                    if (ownerId != null) {
                        activeAnimPreviews.remove(ownerId);
                    }
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 2L, 2L);

        if (ownerId != null) {
            activeAnimPreviews.put(ownerId, new ActiveAnimPreview(task, spawnedPreview));
        }
    }

    public boolean consumeKey(Player player, CrateDefinition crate) {
        KeyMode mode = crate.keyMode == null ? KeyMode.BOTH : crate.keyMode;
        if (mode == KeyMode.FREE) return true;

        if (mode == KeyMode.PHYSICAL || mode == KeyMode.BOTH) {
            ItemStack main = player.getInventory().getItemInMainHand();
            if (isKeyFor(main, crate.id)) {
                main.setAmount(main.getAmount() - 1);
                return true;
            }
            for (ItemStack item : player.getInventory().getContents()) {
                if (isKeyFor(item, crate.id)) {
                    item.setAmount(item.getAmount() - 1);
                    return true;
                }
            }
        }
        if (mode == KeyMode.VIRTUAL || mode == KeyMode.BOTH) {
            return keyStorage.takeKeys(player.getUniqueId(), crate.id, 1);
        }
        return false;
    }

    public boolean isKeyFor(ItemStack item, String crateId) {
        if (item == null || item.getType().isAir()) return false;
        String tag = Items.getString(item, plugin, KEY_PDC);
        return tag != null && tag.equalsIgnoreCase(crateId);
    }

    public ItemStack createPhysicalKey(CrateDefinition crate, int amount) {
        Material mat = Material.matchMaterial(crate.keyMaterial == null ? "TRIPWIRE_HOOK" : crate.keyMaterial.toUpperCase(Locale.ROOT));
        if (mat == null || mat.isAir()) mat = Material.TRIPWIRE_HOOK;
        ItemStack key = CreateItem.createItem(mat, Math.max(1, amount), crate.keyDisplayName, crate.keyLore);
        Items.setString(key, plugin, KEY_PDC, crate.id);
        if (crate.keyGlow) CreateItem.glowItem(key, true);
        return key;
    }

    public CrateReward rollReward(CrateDefinition crate) {
        double total = 0.0;
        for (CrateReward r : crate.rewards) {
            if (r != null && r.weight > 0.0) {
                total += r.weight;
            }
        }
        if (total > 0.0) {
            double pick = ThreadLocalRandom.current().nextDouble() * total;
            double acc = 0.0;
            for (CrateReward r : crate.rewards) {
                if (r != null && r.weight > 0.0) {
                    acc += r.weight;
                    if (pick <= acc) return r;
                }
            }
        }
        return crate.rewards.get(ThreadLocalRandom.current().nextInt(crate.rewards.size()));
    }

    public ItemStack buildRewardItem(CrateReward r) {
        if (r.itemBase64 != null && !r.itemBase64.isBlank()) {
            try {
                ItemStack decoded = CreateItem.deserializeItem(r.itemBase64);
                if (decoded != null && !decoded.getType().isAir()) {
                    decoded.setAmount(Math.max(1, r.amount));
                    return decoded;
                }
            } catch (Throwable ignored) {
            }
        }
        if (r.itemSnbt != null && !r.itemSnbt.isBlank()) {
            try {
                ItemStack created = Bukkit.getItemFactory().createItemStack(r.itemSnbt);
                if (created != null && !created.getType().isAir()) {
                    created.setAmount(Math.max(1, r.amount));
                    return created;
                }
            } catch (Throwable ignored) {
            }
        }
        Material mat = Material.matchMaterial(r.material == null ? "DIAMOND" : r.material.toUpperCase(Locale.ROOT).replace("MINECRAFT:", ""));
        if (mat == null || mat.isAir()) mat = Material.DIAMOND;
        return CreateItem.createItem(mat, Math.max(1, r.amount), r.displayName);
    }

    private void deliverReward(Player player, CrateDefinition crate, CrateReward reward) {
        if (reward == null) return;
        if (player != null && player.isOnline()) {
            if (reward.giveItem) {
                ItemStack stack = buildRewardItem(reward);
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
                for (ItemStack drop : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
            Messages.send(player, "<gray>You won " + reward.displayName + " <dark_gray>x" + Math.max(1, reward.amount) + " <gray>from " + crate.displayName + "<gray>!");
        }
        if (reward.commands != null && player != null) {
            for (String cmd : reward.commands) {
                if (cmd == null || cmd.isBlank()) continue;
                String parsed = cmd.replace("{player}", player.getName())
                        .replace("{crate}", crate.id)
                        .replace("{reward}", reward.id);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
            }
        }
        if (reward.broadcast && player != null) {
            String msg = (reward.broadcastMessage == null || reward.broadcastMessage.isBlank())
                    ? "<gold>{player} <yellow>won {reward} <yellow>from {crate}!"
                    : reward.broadcastMessage;
            msg = msg.replace("{player}", player.getName())
                    .replace("{reward}", reward.displayName)
                    .replace("{crate}", crate.displayName);
            Bukkit.broadcast(Messages.simpleComponent(msg));
        }
    }

    public void finishAllImmediately() {
        stopTicker();
        for (UUID uid : new ArrayList<>(activeAnimPreviews.keySet())) {
            cancelAnimPreview(uid);
        }
        List<RunningOpening> copy;
        synchronized (activeOpenings) {
            copy = new ArrayList<>(activeOpenings);
            activeOpenings.clear();
        }
        for (RunningOpening op : copy) {
            if (!op.completed) {
                finalizeOpening(op);
            }
        }
        animatingPlacedIds.clear();
        lockedPlacedIds.clear();
    }

    private static final double[] IDENTITY_TRACK = {0, 0, 0, 0, 0, 0, 1};

    /**
     * Evaluates two-track composite transform:
     * indices 0..6 = part-specific local transform (ox, oy, oz, rx, ry, rz, scale)
     * indices 7..13 = whole-model ("*") pivot transform (ox, oy, oz, rx, ry, rz, scale)
     */
    private static double[] evaluateCompositeTransform(CrateAnimationDef anim, String partId, double tick) {
        if (anim == null || anim.keyframes == null || anim.keyframes.isEmpty()) return null;

        AnimationKeyframe wPrev = null, wNext = null;
        AnimationKeyframe pPrev = null, pNext = null;
        boolean hasWhole = false;
        boolean hasPart = false;

        for (AnimationKeyframe kf : anim.keyframes) {
            if (kf == null) continue;
            if ("*".equals(kf.partTarget)) {
                hasWhole = true;
                if (kf.tick <= tick) wPrev = kf;
                else if (wNext == null) wNext = kf;
            } else if (matchesPartTarget(kf.partTarget, partId)) {
                hasPart = true;
                if (kf.tick <= tick) pPrev = kf;
                else if (pNext == null) pNext = kf;
            }
        }

        if (!hasWhole && !hasPart) return null;

        double[] whole = hasWhole ? evalTrack(wPrev, wNext, tick, false, anim.durationTicks) : IDENTITY_TRACK;
        double[] part = hasPart ? evalTrack(pPrev, pNext, tick, true, anim.durationTicks) : IDENTITY_TRACK;

        return new double[]{
                part[0], part[1], part[2], part[3], part[4], part[5], part[6],
                whole[0], whole[1], whole[2], whole[3], whole[4], whole[5], whole[6]
        };
    }

    private static double[] evalTrack(AnimationKeyframe prev, AnimationKeyframe next, double tick,
                                      boolean anchorIdentity, int durationTicks) {
        if (prev != null && next != null && next.tick > prev.tick) {
            double t = ease((tick - prev.tick) / (next.tick - prev.tick), next.easing);
            return new double[]{
                    lerp(prev.offsetX, next.offsetX, t),
                    lerp(prev.offsetY, next.offsetY, t),
                    lerp(prev.offsetZ, next.offsetZ, t),
                    lerp(prev.rotX, next.rotX, t),
                    lerp(prev.rotY, next.rotY, t),
                    lerp(prev.rotZ, next.rotZ, t),
                    lerp(prev.scale, next.scale, t)
            };
        }
        if (prev == null && next != null) {
            if (anchorIdentity && next.tick > 0) {
                double t = ease(tick / next.tick, next.easing);
                return new double[]{
                        lerp(0, next.offsetX, t),
                        lerp(0, next.offsetY, t),
                        lerp(0, next.offsetZ, t),
                        lerp(0, next.rotX, t),
                        lerp(0, next.rotY, t),
                        lerp(0, next.rotZ, t),
                        lerp(1, next.scale, t)
                };
            }
            return new double[]{next.offsetX, next.offsetY, next.offsetZ, next.rotX, next.rotY, next.rotZ, next.scale};
        }
        if (prev != null) {
            if (anchorIdentity && durationTicks > prev.tick) {
                double t = ease((tick - prev.tick) / (durationTicks - prev.tick), "SMOOTH_STEP");
                return new double[]{
                        lerp(prev.offsetX, 0, t),
                        lerp(prev.offsetY, 0, t),
                        lerp(prev.offsetZ, 0, t),
                        lerp(prev.rotX, 0, t),
                        lerp(prev.rotY, 0, t),
                        lerp(prev.rotZ, 0, t),
                        lerp(prev.scale, 1, t)
                };
            }
            return new double[]{prev.offsetX, prev.offsetY, prev.offsetZ, prev.rotX, prev.rotY, prev.rotZ, prev.scale};
        }
        return IDENTITY_TRACK;
    }

    private static boolean poseAlmostEquals(double[] a, double[] b) {
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > 1e-4) return false;
        }
        return true;
    }

    private static boolean matchesPartTarget(String target, String partId) {
        if (target == null || target.isBlank()) return false;
        if ("*".equals(target)) return true;
        if (partId.equalsIgnoreCase(target)) return true;
        if (target.endsWith("*")) {
            String prefix = target.substring(0, target.length() - 1).toLowerCase(Locale.ROOT);
            return partId.toLowerCase(Locale.ROOT).startsWith(prefix);
        }
        return false;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double ease(double t, String mode) {
        double c = Math.max(0.0, Math.min(1.0, t));
        if (mode == null) return c;
        return switch (mode.toUpperCase(Locale.ROOT)) {
            case "EASE_IN" -> c * c;
            case "EASE_OUT" -> 1.0 - (1.0 - c) * (1.0 - c);
            case "EASE_IN_OUT" -> c < 0.5 ? 2 * c * c : 1.0 - Math.pow(-2 * c + 2, 2) / 2.0;
            case "BOUNCE" -> {
                double n1 = 7.5625, d1 = 2.75;
                if (c < 1 / d1) yield n1 * c * c;
                else if (c < 2 / d1) { double x = c - 1.5 / d1; yield n1 * x * x + 0.75; }
                else if (c < 2.5 / d1) { double x = c - 2.25 / d1; yield n1 * x * x + 0.9375; }
                else { double x = c - 2.625 / d1; yield n1 * x * x + 0.984375; }
            }
            case "ELASTIC" -> (c == 0.0 || c == 1.0)
                    ? c
                    : Math.pow(2.0, -10.0 * c) * Math.sin((c * 10.0 - 0.75) * (2.0 * Math.PI / 3.0)) + 1.0;
            case "BACK_OUT" -> 1.0 + 2.70158 * Math.pow(c - 1.0, 3) + 1.70158 * Math.pow(c - 1.0, 2);
            case "BACK_IN" -> 2.70158 * c * c * c - 1.70158 * c * c;
            case "SMOOTH_STEP" -> c * c * (3.0 - 2.0 * c);
            case "PULSE" -> Math.sin(c * Math.PI);
            default -> c;
        };
    }
}
