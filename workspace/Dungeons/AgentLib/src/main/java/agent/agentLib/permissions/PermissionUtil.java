package agent.agentLib.permissions;

import agent.agentLib.AgentLib;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PermissionUtil {

    private static final ConcurrentHashMap<UUID, CachedPerms> CACHE = new ConcurrentHashMap<>();

    private record CachedPerms(long expiresAtMs, List<String> positivePerms) {}

    private PermissionUtil() {}

    public static void invalidate(UUID uuid) {
        if (uuid != null) {
            CACHE.remove(uuid);
        }
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static long getTtlMillis() {
        if (AgentLib.INSTANCE == null) {
            return 5000L;
        }
        return Math.max(0L, AgentLib.INSTANCE.getConfig().getLong("Permissions.CacheTtlMillis", 5000L));
    }

    private static List<String> getPositivePermissions(Player player) {
        long ttl = getTtlMillis();
        long now = System.currentTimeMillis();
        UUID uuid = player.getUniqueId();
        if (ttl > 0) {
            CachedPerms cached = CACHE.get(uuid);
            if (cached != null && now < cached.expiresAtMs()) {
                return cached.positivePerms();
            }
        }
        var effective = player.getEffectivePermissions();
        List<String> positive = new ArrayList<>(effective.size());
        for (PermissionAttachmentInfo info : effective) {
            if (info.getValue()) {
                positive.add(info.getPermission());
            }
        }
        if (ttl > 0) {
            CACHE.put(uuid, new CachedPerms(now + ttl, positive));
        }
        return positive;
    }

    public static double getMaxDouble(Player player, String prefix, double defaultValue) {
        int prefixLen = prefix.length();
        boolean found = false;
        double max = defaultValue;
        for (String perm : getPositivePermissions(player)) {
            if (perm.length() <= prefixLen || !perm.regionMatches(true, 0, prefix, 0, prefixLen)) {
                continue;
            }
            try {
                double parsed = Double.parseDouble(perm.substring(prefixLen));
                if (Double.isFinite(parsed) && (!found || parsed > max)) {
                    max = parsed;
                    found = true;
                }
            } catch (NumberFormatException ignored) {}
        }
        return max;
    }

    public static int getMaxInt(Player player, String prefix, int defaultValue) {
        int prefixLen = prefix.length();
        boolean found = false;
        int max = defaultValue;
        for (String perm : getPositivePermissions(player)) {
            if (perm.length() <= prefixLen || !perm.regionMatches(true, 0, prefix, 0, prefixLen)) {
                continue;
            }
            try {
                int parsed = Integer.parseInt(perm.substring(prefixLen));
                if (!found || parsed > max) {
                    max = parsed;
                    found = true;
                }
            } catch (NumberFormatException ignored) {}
        }
        return max;
    }

    public static int getMaxIntMatchingAny(Player player, String prefixA, String prefixB, int defaultValue) {
        int lenA = prefixA.length();
        int lenB = prefixB.length();
        boolean found = false;
        int max = defaultValue;
        for (String perm : getPositivePermissions(player)) {
            int matchLen = -1;
            if (perm.length() > lenA && perm.regionMatches(true, 0, prefixA, 0, lenA)) {
                matchLen = lenA;
            } else if (perm.length() > lenB && perm.regionMatches(true, 0, prefixB, 0, lenB)) {
                matchLen = lenB;
            }
            if (matchLen < 0) {
                continue;
            }
            try {
                int parsed = Integer.parseInt(perm.substring(matchLen));
                if (!found || parsed > max) {
                    max = parsed;
                    found = true;
                }
            } catch (NumberFormatException ignored) {}
        }
        return max;
    }

    public static double getSumDouble(Player player, String prefix) {
        int prefixLen = prefix.length();
        double sum = 0.0;
        for (String perm : getPositivePermissions(player)) {
            if (perm.length() <= prefixLen || !perm.regionMatches(true, 0, prefix, 0, prefixLen)) {
                continue;
            }
            try {
                double parsed = Double.parseDouble(perm.substring(prefixLen));
                if (Double.isFinite(parsed)) {
                    sum += parsed;
                }
            } catch (NumberFormatException ignored) {}
        }
        return sum;
    }

    public static double[] extractDoubleStats(Player player, String[] prefixes, boolean sumMode) {
        int count = prefixes.length;
        double[] results = new double[count];
        boolean[] found = sumMode ? null : new boolean[count];
        for (String perm : getPositivePermissions(player)) {
            for (int i = 0; i < count; i++) {
                String prefix = prefixes[i];
                int prefixLen = prefix.length();
                if (perm.length() <= prefixLen || !perm.regionMatches(true, 0, prefix, 0, prefixLen)) {
                    continue;
                }
                try {
                    double parsed = Double.parseDouble(perm.substring(prefixLen));
                    if (!Double.isFinite(parsed)) {
                        continue;
                    }
                    if (sumMode) {
                        results[i] += parsed;
                    } else if (!found[i] || parsed > results[i]) {
                        results[i] = parsed;
                        found[i] = true;
                    }
                } catch (NumberFormatException ignored) {}
                break;
            }
        }
        return results;
    }

    public static double getStatFromPermissions(Player player, String prefix, String mode) {
        if ("SUM".equalsIgnoreCase(mode)) {
            return getSumDouble(player, prefix);
        }
        return getMaxDouble(player, prefix, 0.0);
    }
}
