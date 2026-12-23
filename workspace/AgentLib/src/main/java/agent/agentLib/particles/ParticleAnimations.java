package agent.agentLib.particles;

import agent.agentLib.AgentLib;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

public class ParticleAnimations {

    private static final List<ActiveAnimation> ACTIVE = new ArrayList<>();
    private static BukkitTask sharedTask;
    private static int activeInterval = 2;

    private interface ActiveAnimation {
        boolean step(int tickInterval, double viewerRadius, int maxViewers);
    }

    private static int getMaxConcurrent() {
        return AgentLib.INSTANCE == null ? 40 : Math.max(1, AgentLib.INSTANCE.getConfig().getInt("Particles.MaxConcurrentAnimations", 40));
    }

    private static double getViewerRadius() {
        return AgentLib.INSTANCE == null ? 24.0 : Math.max(4.0, AgentLib.INSTANCE.getConfig().getDouble("Particles.ViewerRadius", 24.0));
    }

    private static int getMaxViewers() {
        return AgentLib.INSTANCE == null ? 32 : Math.max(1, AgentLib.INSTANCE.getConfig().getInt("Particles.MaxViewersPerAnimation", 32));
    }

    private static int getTickInterval() {
        return AgentLib.INSTANCE == null ? 2 : Math.max(1, AgentLib.INSTANCE.getConfig().getInt("Particles.TickInterval", 2));
    }

    private static BukkitTask enqueue(Plugin plugin, ActiveAnimation animation) {
        if (ACTIVE.size() >= getMaxConcurrent()) {
            return null;
        }
        ACTIVE.add(animation);
        int desiredInterval = getTickInterval();
        if (sharedTask == null || sharedTask.isCancelled()) {
            activeInterval = desiredInterval;
            Plugin owner = AgentLib.INSTANCE != null && AgentLib.INSTANCE.isEnabled() ? AgentLib.INSTANCE : plugin;
            sharedTask = Bukkit.getScheduler().runTaskTimer(owner, ParticleAnimations::tickAll, 1L, activeInterval);
        }
        return sharedTask;
    }

    private static void tickAll() {
        if (ACTIVE.isEmpty()) {
            stopTask();
            return;
        }
        double viewerRadius = getViewerRadius();
        int maxViewers = getMaxViewers();
        Iterator<ActiveAnimation> iterator = ACTIVE.iterator();
        while (iterator.hasNext()) {
            boolean keepRunning;
            try {
                keepRunning = iterator.next().step(activeInterval, viewerRadius, maxViewers);
            } catch (RuntimeException ex) {
                keepRunning = false;
            }
            if (!keepRunning) {
                iterator.remove();
            }
        }
        if (ACTIVE.isEmpty()) {
            stopTask();
        }
    }

    private static void stopTask() {
        if (sharedTask != null) {
            sharedTask.cancel();
            sharedTask = null;
        }
    }

    public static void shutdown() {
        ACTIVE.clear();
        stopTask();
    }

    private static List<Player> collectViewers(World world, Location base, UUID priorityViewerUuid, double viewerRadius, int maxViewers) {
        List<Player> viewers = new ArrayList<>(Math.min(maxViewers, 8));
        if (priorityViewerUuid != null) {
            Player priority = Bukkit.getPlayer(priorityViewerUuid);
            if (priority != null && priority.isOnline() && world.equals(priority.getWorld())) {
                double maxDistSq = viewerRadius * viewerRadius;
                if (priority.getLocation().distanceSquared(base) <= maxDistSq) {
                    viewers.add(priority);
                }
            }
        }
        if (viewers.size() >= maxViewers) {
            return viewers;
        }
        Collection<Player> nearby = world.getNearbyPlayers(base, viewerRadius);
        for (Player p : nearby) {
            if (priorityViewerUuid != null && priorityViewerUuid.equals(p.getUniqueId())) {
                continue;
            }
            viewers.add(p);
            if (viewers.size() >= maxViewers) {
                break;
            }
        }
        return viewers;
    }

    public static BukkitTask circleSpiralUp(Plugin plugin, Location location, Particle particle, double angle, double radius, double height, double heightStep, double angularStep) {
        World world = location.getWorld();
        if (world == null) {
            return null;
        }
        Location base = location.clone();
        int chunkX = base.getBlockX() >> 4;
        int chunkZ = base.getBlockZ() >> 4;
        return enqueue(plugin, new ActiveAnimation() {
            private double currentAngle = angle;
            private double y = 0;

            @Override
            public boolean step(int tickInterval, double viewerRadius, int maxViewers) {
                if (y > height || !world.isChunkLoaded(chunkX, chunkZ)) {
                    return false;
                }
                List<Player> viewers = collectViewers(world, base, null, viewerRadius, maxViewers);
                if (!viewers.isEmpty()) {
                    for (int s = 0; s < tickInterval && y <= height; s++) {
                        double x = base.getX() + Math.cos(currentAngle) * radius;
                        double z = base.getZ() + Math.sin(currentAngle) * radius;
                        for (Player viewer : viewers) {
                            viewer.spawnParticle(particle, x, base.getY() + y, z, 1);
                        }
                        y += heightStep;
                        currentAngle += angularStep;
                    }
                } else {
                    y += heightStep * tickInterval;
                    currentAngle += angularStep * tickInterval;
                }
                return y <= height;
            }
        });
    }

    /**
     * Animates an upward-shooting multi-color burst cycling through every provided color.
     */
    public static BukkitTask shootUpMultiColor(Plugin plugin, Location origin, List<Color> colors, double height, double radius, int ticks, float particleSize) {
        return shootUpMultiColor(plugin, origin, null, colors, height, radius, ticks, particleSize);
    }

    /**
     * Animates an upward-shooting multi-color burst cycling through every provided color,
     * prioritizing the given player inside the per-animation viewer cap.
     */
    public static BukkitTask shootUpMultiColor(Plugin plugin, Location origin, Player priorityViewer, List<Color> colors, double height, double radius, int ticks, float particleSize) {
        World world = origin.getWorld();
        if (world == null || colors == null || colors.isEmpty()) {
            return null;
        }
        int strands = colors.size();
        Particle.DustOptions[] strandDust = new Particle.DustOptions[strands];
        Particle.DustOptions[] coreDust = new Particle.DustOptions[strands];
        for (int i = 0; i < strands; i++) {
            Color color = colors.get(i);
            strandDust[i] = new Particle.DustOptions(color, particleSize);
            coreDust[i] = new Particle.DustOptions(color, particleSize * 1.15f);
        }
        int totalTicks = Math.max(4, ticks);
        Location base = origin.clone();
        int chunkX = base.getBlockX() >> 4;
        int chunkZ = base.getBlockZ() >> 4;
        UUID priorityUuid = priorityViewer != null ? priorityViewer.getUniqueId() : null;
        double twoPiOverStrands = (2.0 * Math.PI) / strands;

        return enqueue(plugin, new ActiveAnimation() {
            private int tick = 0;

            @Override
            public boolean step(int tickInterval, double viewerRadius, int maxViewers) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    return false;
                }
                List<Player> viewers = collectViewers(world, base, priorityUuid, viewerRadius, maxViewers);
                if (tick >= totalTicks) {
                    double topY = base.getY() + height;
                    for (Player viewer : viewers) {
                        viewer.spawnParticle(Particle.END_ROD, base.getX(), topY, base.getZ(), 8, 0.18, 0.18, 0.18, 0.04);
                    }
                    return false;
                }

                if (!viewers.isEmpty()) {
                    double progress = (double) tick / totalTicks;
                    double y = base.getY() + height * progress;
                    double currentRadius = radius * (1.0 - progress * 0.55);
                    double baseAngle = progress * Math.PI * 3.0;

                    for (int i = 0; i < strands; i++) {
                        double angle = baseAngle + (twoPiOverStrands * i);
                        double x = base.getX() + Math.cos(angle) * currentRadius;
                        double z = base.getZ() + Math.sin(angle) * currentRadius;
                        Particle.DustOptions dust = strandDust[i];
                        for (Player viewer : viewers) {
                            viewer.spawnParticle(Particle.DUST, x, y, z, 2, 0.04, 0.04, 0.04, 0, dust);
                        }
                    }

                    Particle.DustOptions core = coreDust[tick % strands];
                    for (Player viewer : viewers) {
                        viewer.spawnParticle(Particle.DUST, base.getX(), y, base.getZ(), 2, 0.05, 0.05, 0.05, 0, core);
                    }
                }

                tick += tickInterval;
                return true;
            }
        });
    }
}
