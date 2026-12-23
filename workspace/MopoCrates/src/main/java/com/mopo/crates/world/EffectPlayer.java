package com.mopo.crates.world;

import com.mopo.crates.api.CustomEffectHandler;
import com.mopo.crates.api.MopoCratesRegistry;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateEffectDef.EffectLayer;
import com.mopo.crates.model.CrateEffectDef.EffectSound;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Renders particle layers and sound triggers with per-tick budgets, idle throttling multipliers,
 * and distance-based particle LOD to protect server TPS and client frame rate.
 */
public class EffectPlayer {
    private record ViewerEntry(Player player, int stride) {
    }

    private final JavaPlugin plugin;
    private final MopoCratesRegistry registry;
    private double viewerRadius;
    private int maxViewers;
    private int maxParticlesPerTick = 160;
    private int maxParticlesPerLayer = 48;
    private double idleParticleMultiplier = 1.0;
    private boolean distanceLod = true;
    private int remainingBudget = 160;

    public EffectPlayer(JavaPlugin plugin, MopoCratesRegistry registry, double viewerRadius, int maxViewers) {
        this.plugin = plugin;
        this.registry = registry;
        this.viewerRadius = Math.max(4.0, viewerRadius);
        this.maxViewers = Math.max(1, maxViewers);
    }

    public void updateLimits(double viewerRadius, int maxViewers) {
        this.viewerRadius = Math.max(4.0, viewerRadius);
        this.maxViewers = Math.max(1, maxViewers);
    }

    public void updatePerformanceSettings(int maxParticlesPerTick, int maxParticlesPerLayer,
                                          double idleParticleMultiplier, boolean distanceLod) {
        this.maxParticlesPerTick = Math.max(16, maxParticlesPerTick);
        this.maxParticlesPerLayer = Math.max(4, maxParticlesPerLayer);
        this.idleParticleMultiplier = Math.max(0.0, Math.min(1.0, idleParticleMultiplier));
        this.distanceLod = distanceLod;
        this.remainingBudget = this.maxParticlesPerTick;
    }

    public void beginTickBudget() {
        this.remainingBudget = this.maxParticlesPerTick;
    }

    public List<Player> getNearbyViewers(Location center, Player priority) {
        List<ViewerEntry> entries = getNearbyViewerEntries(center, priority);
        List<Player> viewers = new ArrayList<>(entries.size());
        for (ViewerEntry e : entries) {
            viewers.add(e.player());
        }
        return viewers;
    }

    private List<ViewerEntry> getNearbyViewerEntries(Location center, Player priority) {
        List<ViewerEntry> viewers = new ArrayList<>();
        if (center == null || center.getWorld() == null) return viewers;
        World world = center.getWorld();
        double rSq = viewerRadius * viewerRadius;
        if (priority != null && priority.isOnline() && priority.getWorld().equals(world)) {
            double dSq = priority.getLocation().distanceSquared(center);
            if (dSq <= rSq) {
                viewers.add(new ViewerEntry(priority, computeStride(dSq, rSq)));
            }
        }
        for (Player p : world.getPlayers()) {
            if (viewers.size() >= maxViewers) break;
            if (priority != null && p.getUniqueId().equals(priority.getUniqueId())) continue;
            double dSq = p.getLocation().distanceSquared(center);
            if (dSq <= rSq) {
                viewers.add(new ViewerEntry(p, computeStride(dSq, rSq)));
            }
        }
        return viewers;
    }

    private int computeStride(double distSq, double radiusSq) {
        if (!distanceLod || radiusSq <= 0.0) return 1;
        double ratio = distSq / radiusSq;
        if (ratio <= 0.25) return 1;      // <= 50% radius: full density
        if (ratio <= 0.64) return 2;      // <= 80% radius: half density
        return 4;                         // > 80% radius: quarter density
    }

    public void playEffectTick(String effectId, Location center, int tick, boolean includeSounds, Player priorityViewer) {
        playEffectTick(effectId, center, tick, 2, includeSounds, priorityViewer, false);
    }

    public void playEffectTick(String effectId, Location center, int tick, int stepTicks,
                               boolean includeSounds, Player priorityViewer, boolean isIdle) {
        if (effectId == null || effectId.isBlank() || center == null || center.getWorld() == null) return;
        if (isIdle && idleParticleMultiplier <= 0.0) return;
        if (!center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) return;

        List<ViewerEntry> viewers = getNearbyViewerEntries(center, priorityViewer);
        if (viewers.isEmpty()) return;

        CustomEffectHandler custom = registry.getCustomEffect(effectId);
        if (custom != null) {
            List<Player> plain = new ArrayList<>(viewers.size());
            for (ViewerEntry ve : viewers) plain.add(ve.player());
            custom.play(center, tick, plain);
        }

        CrateEffectDef def = registry.getEffect(effectId).orElse(null);
        if (def == null) return;

        int safeStep = Math.max(1, stepTicks);
        for (EffectLayer layer : def.layers) {
            if (layer == null) continue;
            if (remainingBudget <= 0) break;
            int interval = Math.max(1, layer.intervalTicks);
            if (tick != 0 && (tick % interval) >= safeStep) continue;
            renderLayer(layer, center, tick, viewers, isIdle);
        }

        if (includeSounds && def.sounds != null) {
            List<Player> plain = new ArrayList<>(viewers.size());
            for (ViewerEntry ve : viewers) plain.add(ve.player());
            for (EffectSound s : def.sounds) {
                if (s == null || s.soundId == null || s.soundId.isBlank()) continue;
                if (s.delayTicks <= 0) {
                    SoundHook.play(center, s.soundId, s.volume, s.pitch, viewerRadius, plain);
                } else {
                    Bukkit.getScheduler().runTaskLater(plugin, () ->
                            SoundHook.play(center, s.soundId, s.volume, s.pitch, viewerRadius, null), s.delayTicks);
                }
            }
        }
    }

    public void playEffectBurst(String effectId, Location center, Player priorityViewer) {
        if (remainingBudget <= 0) {
            remainingBudget = Math.max(remainingBudget, maxParticlesPerLayer * 2);
        }
        playEffectTick(effectId, center, 0, 2, true, priorityViewer, false);
    }

    private void renderLayer(EffectLayer layer, Location center, int tick, List<ViewerEntry> viewers, boolean isIdle) {
        Particle particle = resolveParticle(layer.particle);
        if (particle == null) particle = Particle.DUST;
        Object data = buildParticleData(particle, layer);

        double t = tick * 0.12;
        int rawCount = layer.count;
        if (isIdle) {
            rawCount = (int) Math.round(rawCount * idleParticleMultiplier);
            if (rawCount <= 0) return;
        }
        int count = Math.max(1, Math.min(maxParticlesPerLayer, rawCount));
        if (count > remainingBudget) {
            count = remainingBudget;
        }
        if (count <= 0) return;
        remainingBudget -= count;

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double r = layer.radius;
        double h = layer.height;
        double cy = center.getY() + layer.yOffset;
        double cx = center.getX();
        double cz = center.getZ();
        String shape = layer.shape == null ? "RING" : layer.shape.toUpperCase(Locale.ROOT);

        switch (shape) {
            case "RING", "HALO" -> {
                for (int i = 0; i < count; i++) {
                    double angle = (Math.PI * 2.0 * i / count) + t;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * r, cy, cz + Math.sin(angle) * r, 0, 0, 0, layer.speed, data);
                }
            }
            case "HELIX" -> {
                for (int i = 0; i < count; i++) {
                    double prog = (double) i / count;
                    double angle = prog * Math.PI * 4.0 + t;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * r, cy + prog * h, cz + Math.sin(angle) * r, 0, 0, 0, layer.speed, data);
                }
            }
            case "DOUBLE_HELIX" -> {
                int half = Math.max(1, count / 2);
                int idx = 0;
                for (int i = 0; i < half; i++) {
                    double prog = (double) i / half;
                    double angle = prog * Math.PI * 4.0 + t;
                    double y = cy + prog * h;
                    spawn(viewers, idx++, particle, cx + Math.cos(angle) * r, y, cz + Math.sin(angle) * r, 0, 0, 0, layer.speed, data);
                    spawn(viewers, idx++, particle, cx + Math.cos(angle + Math.PI) * r, y, cz + Math.sin(angle + Math.PI) * r, 0, 0, 0, layer.speed, data);
                }
            }
            case "SPIRAL" -> {
                for (int i = 0; i < count; i++) {
                    double prog = (double) i / count;
                    double sr = r * prog;
                    double angle = prog * Math.PI * 6.0 + t * 1.4;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * sr, cy + prog * h, cz + Math.sin(angle) * sr, 0, 0, 0, layer.speed, data);
                }
            }
            case "VORTEX" -> {
                for (int i = 0; i < count; i++) {
                    double prog = (double) i / count;
                    double vr = r * (1.0 - prog * 0.72);
                    double angle = prog * Math.PI * 5.0 - t * 1.6;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * vr, cy + prog * h, cz + Math.sin(angle) * vr, 0, 0, 0, layer.speed, data);
                }
            }
            case "SPHERE" -> {
                double golden = Math.PI * (3.0 - Math.sqrt(5.0));
                for (int i = 0; i < count; i++) {
                    double y = 1.0 - (i / (double) Math.max(1, count - 1)) * 2.0;
                    double rad = Math.sqrt(Math.max(0.0, 1.0 - y * y));
                    double theta = golden * i + t;
                    spawn(viewers, i, particle, cx + Math.cos(theta) * rad * r, cy + y * r, cz + Math.sin(theta) * rad * r, 0, 0, 0, layer.speed, data);
                }
            }
            case "BEAM" -> {
                double spread = r * 0.25;
                for (int i = 0; i < count; i++) {
                    double prog = (double) i / count;
                    double ox = (rng.nextDouble() - 0.5) * spread;
                    double oz = (rng.nextDouble() - 0.5) * spread;
                    spawn(viewers, i, particle, cx + ox, cy + prog * h, cz + oz, 0, 0, 0, layer.speed, data);
                }
            }
            case "FOUNTAIN" -> {
                for (int i = 0; i < count; i++) {
                    double angle = (Math.PI * 2.0 * i / count) + t * 0.6;
                    double dx = Math.cos(angle) * r * 0.35;
                    double dz = Math.sin(angle) * r * 0.35;
                    spawn(viewers, i, particle, cx + dx * 0.3, cy, cz + dz * 0.3, dx, h * 0.22, dz, Math.max(0.08, layer.speed), data);
                }
            }
            case "BURST" -> {
                for (int i = 0; i < count; i++) {
                    double ox = (rng.nextDouble() - 0.5) * r;
                    double oy = (rng.nextDouble() - 0.5) * h;
                    double oz = (rng.nextDouble() - 0.5) * r;
                    spawn(viewers, i, particle, cx, cy, cz, ox, oy, oz, Math.max(0.05, layer.speed), data);
                }
            }
            case "STAR" -> {
                int points = 10;
                double outerR = r;
                double innerR = r * 0.42;
                double[] vx = new double[points];
                double[] vz = new double[points];
                for (int i = 0; i < points; i++) {
                    double a = (Math.PI * 2.0 * i / points) + t * 0.7;
                    double rad = (i % 2 == 0) ? outerR : innerR;
                    vx[i] = cx + Math.cos(a) * rad;
                    vz[i] = cz + Math.sin(a) * rad;
                }
                for (int i = 0; i < count; i++) {
                    double pos = ((double) i / count) * points;
                    int seg = ((int) Math.floor(pos)) % points;
                    int next = (seg + 1) % points;
                    double frac = pos - Math.floor(pos);
                    double px = vx[seg] + (vx[next] - vx[seg]) * frac;
                    double pz = vz[seg] + (vz[next] - vz[seg]) * frac;
                    spawn(viewers, i, particle, px, cy, pz, 0, 0, 0, layer.speed, data);
                }
            }
            case "SHOCKWAVE" -> {
                double sr = r * (((tick % 24) + 1) / 24.0);
                for (int i = 0; i < count; i++) {
                    double angle = (Math.PI * 2.0 * i / count);
                    spawn(viewers, i, particle, cx + Math.cos(angle) * sr, cy, cz + Math.sin(angle) * sr, 0, 0, 0, layer.speed, data);
                }
            }
            case "TORNADO" -> {
                for (int i = 0; i < count; i++) {
                    double prog = (double) i / count;
                    double vr = r * (0.22 + prog * 1.15);
                    double angle = prog * Math.PI * 8.0 + t * 2.2;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * vr, cy + prog * h, cz + Math.sin(angle) * vr, 0, 0, 0, layer.speed, data);
                }
            }
            case "PILLARS" -> {
                int perPillar = Math.max(1, count / 4);
                int idx = 0;
                for (int q = 0; q < 4; q++) {
                    double angle = q * (Math.PI / 2.0) + t * 0.35;
                    double px = cx + Math.cos(angle) * r;
                    double pz = cz + Math.sin(angle) * r;
                    for (int i = 0; i < perPillar; i++) {
                        double prog = perPillar == 1 ? 0.5 : (double) i / (perPillar - 1);
                        spawn(viewers, idx++, particle, px, cy + prog * h, pz, 0, 0, 0, layer.speed, data);
                    }
                }
            }
            case "ORBIT_RINGS" -> {
                int half = Math.max(1, count / 2);
                double tilt = Math.toRadians(40.0);
                double cosT = Math.cos(tilt);
                double sinT = Math.sin(tilt);
                int idx = 0;
                for (int i = 0; i < half; i++) {
                    double a1 = (Math.PI * 2.0 * i / half) + t * 1.2;
                    double ox1 = Math.cos(a1) * r;
                    double oz1 = Math.sin(a1) * r;
                    spawn(viewers, idx++, particle, cx + ox1, cy + oz1 * sinT, cz + oz1 * cosT, 0, 0, 0, layer.speed, data);

                    double a2 = (Math.PI * 2.0 * i / half) - t * 1.2;
                    double ox2 = Math.cos(a2) * r;
                    double oz2 = Math.sin(a2) * r;
                    spawn(viewers, idx++, particle, cx + ox2, cy - oz2 * sinT, cz + oz2 * cosT, 0, 0, 0, layer.speed, data);
                }
            }
            case "RUNE_CIRCLE" -> {
                int outerCount = Math.max(4, (count * 2) / 3);
                int innerCount = Math.max(4, count - outerCount);
                int idx = 0;
                for (int i = 0; i < outerCount; i++) {
                    double angle = (Math.PI * 2.0 * i / outerCount) + t * 0.5;
                    spawn(viewers, idx++, particle, cx + Math.cos(angle) * r, cy, cz + Math.sin(angle) * r, 0, 0, 0, layer.speed, data);
                }
                double ir = r * 0.78;
                double[] sqX = new double[4];
                double[] sqZ = new double[4];
                for (int q = 0; q < 4; q++) {
                    double a = q * (Math.PI / 2.0) - t * 0.7;
                    sqX[q] = cx + Math.cos(a) * ir;
                    sqZ[q] = cz + Math.sin(a) * ir;
                }
                for (int i = 0; i < innerCount; i++) {
                    double pos = ((double) i / innerCount) * 4.0;
                    int seg = ((int) Math.floor(pos)) % 4;
                    int next = (seg + 1) % 4;
                    double frac = pos - Math.floor(pos);
                    double px = sqX[seg] + (sqX[next] - sqX[seg]) * frac;
                    double pz = sqZ[seg] + (sqZ[next] - sqZ[seg]) * frac;
                    spawn(viewers, idx++, particle, px, cy, pz, 0, 0, 0, layer.speed, data);
                }
            }
            case "GALAXY" -> {
                for (int i = 0; i < count; i++) {
                    int arm = i % 3;
                    double prog = (double) i / count;
                    double gr = r * prog;
                    double angle = arm * (Math.PI * 2.0 / 3.0) + prog * 3.8 + t * 0.8;
                    double wy = Math.sin(prog * Math.PI * 2.0 + t) * h * 0.12;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * gr, cy + wy, cz + Math.sin(angle) * gr, 0, 0, 0, layer.speed, data);
                }
            }
            case "RAIN" -> {
                for (int i = 0; i < count; i++) {
                    double a = rng.nextDouble() * Math.PI * 2.0;
                    double dr = Math.sqrt(rng.nextDouble()) * r;
                    spawn(viewers, i, particle, cx + Math.cos(a) * dr, cy + h, cz + Math.sin(a) * dr, 0, -0.35, 0, Math.max(0.06, layer.speed), data);
                }
            }
            case "HEART_WAVE" -> {
                double cosR = Math.cos(t * 0.5);
                double sinR = Math.sin(t * 0.5);
                double scale = r / 16.0;
                for (int i = 0; i < count; i++) {
                    double a = (Math.PI * 2.0 * i / count);
                    double hx = 16.0 * Math.pow(Math.sin(a), 3);
                    double hz = 13.0 * Math.cos(a) - 5.0 * Math.cos(2.0 * a) - 2.0 * Math.cos(3.0 * a) - Math.cos(4.0 * a);
                    double rx = (hx * cosR - hz * sinR) * scale;
                    double rz = (hx * sinR + hz * cosR) * scale;
                    spawn(viewers, i, particle, cx + rx, cy, cz + rz, 0, 0, 0, layer.speed, data);
                }
            }
            case "CROWN" -> {
                for (int i = 0; i < count; i++) {
                    double angle = (Math.PI * 2.0 * i / count) + t * 0.8;
                    double wy = Math.abs(Math.sin(angle * 3.0)) * h * 0.45;
                    spawn(viewers, i, particle, cx + Math.cos(angle) * r, cy + wy, cz + Math.sin(angle) * r, 0, 0, 0, layer.speed, data);
                }
            }
            default -> spawn(viewers, 0, particle, cx, cy, cz, r * 0.5, h * 0.3, r * 0.5, layer.speed, data);
        }
    }

    private void spawn(List<ViewerEntry> viewers, int particleIndex, Particle particle,
                       double x, double y, double z,
                       double ox, double oy, double oz, double speed, Object data) {
        for (ViewerEntry entry : viewers) {
            if (entry.stride() > 1 && (particleIndex % entry.stride()) != 0) continue;
            Player p = entry.player();
            if (!p.isOnline()) continue;
            try {
                if (data != null) {
                    p.spawnParticle(particle, x, y, z, 1, ox, oy, oz, speed, data);
                } else {
                    p.spawnParticle(particle, x, y, z, 1, ox, oy, oz, speed);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private Object buildParticleData(Particle particle, EffectLayer layer) {
        if (particle == Particle.DUST) {
            return new Particle.DustOptions(parseHexColor(layer.colorHex), layer.dustSize);
        }
        if (particle == Particle.DUST_COLOR_TRANSITION) {
            return new Particle.DustTransition(parseHexColor(layer.colorHex), parseHexColor(layer.colorEndHex), layer.dustSize);
        }
        return null;
    }

    private Particle resolveParticle(String name) {
        if (name == null || name.isBlank()) return Particle.DUST;
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Particle.DUST;
        }
    }

    public static Color parseHexColor(String hex) {
        if (hex == null || hex.isBlank()) return Color.fromRGB(255, 209, 102);
        String clean = hex.trim().replace("#", "");
        if (clean.length() != 6) return Color.fromRGB(255, 209, 102);
        try {
            int rgb = Integer.parseInt(clean, 16);
            return Color.fromRGB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        } catch (NumberFormatException e) {
            return Color.fromRGB(255, 209, 102);
        }
    }
}
