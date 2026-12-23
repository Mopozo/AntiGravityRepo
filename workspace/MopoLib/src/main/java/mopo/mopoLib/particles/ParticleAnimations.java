package mopo.mopoLib.particles;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;


public class ParticleAnimations {

        public static BukkitTask circleSpiralUp(Plugin plugin, Location location, Particle particle, double angle, double radius, double height, double heightStep, double angularStep) {
            return new BukkitRunnable() {
                private double currentAngle = angle;
                private double y = 0;

                @Override
                public void run() {
                    if (y > height) {
                        cancel();
                        return;
                    }
                    double x = location.getX() + Math.cos(currentAngle) * radius;
                    double z = location.getZ() + Math.sin(currentAngle) * radius;
                    location.getWorld().spawnParticle(particle, x, location.getY() + y, z, 1);

                    y += heightStep;
                    currentAngle += angularStep;
                }
            }.runTaskTimer(plugin,0, 1);

        }

}
