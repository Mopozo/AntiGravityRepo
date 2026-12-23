package com.mopo.crates.world;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

/**
 * Plays vanilla sounds and optionally delegates {@code mopo:<trackName>} sounds
 * to MopoEssentialsPlugin's Sound Studio API via safe reflection.
 */
public final class SoundHook {
    private static boolean mopoChecked = false;
    private static Object mopoApi = null;
    private static Method playTrackAtMethod = null;

    private SoundHook() {
    }

    public static void play(Location location, String soundId, float volume, float pitch, double radius, List<Player> viewers) {
        if (location == null || location.getWorld() == null || soundId == null || soundId.isBlank()) {
            return;
        }
        String trimmed = soundId.trim();
        if (trimmed.toLowerCase(Locale.ROOT).startsWith("mopo:")) {
            String trackName = trimmed.substring(5).trim();
            if (tryPlayMopoTrack(location, trackName, radius)) {
                return;
            }
            // Fallback vanilla chime if MopoEssentialsPlugin is not installed
            playVanilla(location, "BLOCK_NOTE_BLOCK_PLING", volume, pitch, viewers);
            return;
        }
        playVanilla(location, trimmed, volume, pitch, viewers);
    }

    private static void playVanilla(Location loc, String rawSound, float volume, float pitch, List<Player> viewers) {
        Sound sound = resolveSound(rawSound);
        if (sound != null) {
            if (viewers != null) {
                for (Player p : viewers) {
                    if (p != null && p.isOnline()) {
                        p.playSound(loc, sound, SoundCategory.MASTER, volume, pitch);
                    }
                }
            } else {
                loc.getWorld().playSound(loc, sound, SoundCategory.MASTER, volume, pitch);
            }
        } else {
            String key = rawSound.toLowerCase(Locale.ROOT);
            if (!key.contains(":")) key = "minecraft:" + key;
            if (viewers != null) {
                for (Player p : viewers) {
                    if (p != null && p.isOnline()) {
                        p.playSound(loc, key, SoundCategory.MASTER, volume, pitch);
                    }
                }
            } else {
                loc.getWorld().playSound(loc, key, SoundCategory.MASTER, volume, pitch);
            }
        }
    }

    private static Sound resolveSound(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        NamespacedKey key;
        if (lower.contains(":")) {
            key = NamespacedKey.fromString(lower);
        } else {
            key = NamespacedKey.minecraft(lower.replace('_', '.'));
        }
        if (key != null) {
            Sound s = Registry.SOUNDS.get(key);
            if (s != null) return s;
        }
        return null;
    }

    private static boolean tryPlayMopoTrack(Location loc, String trackName, double radius) {
        if (trackName.isEmpty()) return false;
        if (!mopoChecked) {
            mopoChecked = true;
            Plugin plugin = Bukkit.getPluginManager().getPlugin("MopoEssentialsPlugin");
            if (plugin != null && plugin.isEnabled()) {
                try {
                    Class<?> entry = Class.forName("com.mopo.essentials.plugin.api.MopoEssentials");
                    Method getApi = entry.getMethod("getAPI");
                    mopoApi = getApi.invoke(null);
                    if (mopoApi != null) {
                        playTrackAtMethod = mopoApi.getClass().getMethod("playTrackAt", Location.class, String.class, double.class);
                    }
                } catch (Throwable ignored) {
                    mopoApi = null;
                    playTrackAtMethod = null;
                }
            }
        }
        if (mopoApi == null || playTrackAtMethod == null) return false;
        try {
            playTrackAtMethod.invoke(mopoApi, loc, trackName, radius);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void resetHook() {
        mopoChecked = false;
        mopoApi = null;
        playTrackAtMethod = null;
    }
}
