package mopo.mopoRngFishing.manager;

import agent.agentLib.colors.ColorUtil;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.Rarity;
import org.bukkit.Color;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RarityManager {

    private final MopoRngFishing plugin;
    private final Map<String, Rarity> rarities = new LinkedHashMap<>();
    private List<Rarity> sorted = List.of();
    private int minParticleOrder = 3;
    private int broadcastOrder = 5;

    public RarityManager(MopoRngFishing plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        rarities.clear();
        minParticleOrder = plugin.getConfig().getInt("settings.minParticleRarityOrder", 3);
        broadcastOrder = plugin.getConfig().getInt("settings.broadcastRarityOrder", 5);

        ConfigurationSection section = plugin.getConfig().getConfigurationSection("rarities");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection sub = section.getConfigurationSection(key);
                if (sub == null) continue;
                String displayName = sub.getString("displayName", key);
                int order = sub.getInt("order", 1);
                List<String> hexColors = sub.getStringList("colors");
                if (hexColors.isEmpty()) {
                    hexColors = List.of("#FFFFFF");
                }
                List<Color> colors = new ArrayList<>();
                for (String hex : hexColors) {
                    try {
                        colors.add(ColorUtil.fromHex(hex));
                    } catch (IllegalArgumentException ex) {
                        plugin.getLogger().warning("Invalid hex color '" + hex + "' for rarity " + key);
                    }
                }
                if (colors.isEmpty()) {
                    colors.add(Color.WHITE);
                }
                rarities.put(key.toLowerCase(), new Rarity(key, displayName, order, colors, hexColors));
            }
        }

        if (rarities.isEmpty()) {
            rarities.put("common", new Rarity("common", "<gray>Common", 1, List.of(Color.SILVER, Color.WHITE), List.of("#B0B0B0", "#FFFFFF")));
        }

        sorted = rarities.values().stream()
                .sorted(Comparator.comparingInt(Rarity::getOrder))
                .toList();
    }

    public Rarity getRarity(String id) {
        if (id == null) return sorted.getFirst();
        return rarities.getOrDefault(id.toLowerCase(), sorted.getFirst());
    }

    public boolean exists(String id) {
        return id != null && rarities.containsKey(id.toLowerCase());
    }

    public List<Rarity> getAllSorted() {
        return sorted;
    }

    public List<String> getIds() {
        return sorted.stream().map(Rarity::getId).toList();
    }

    public Rarity getNextRarity(String currentId) {
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).getId().equalsIgnoreCase(currentId)) {
                return sorted.get((i + 1) % sorted.size());
            }
        }
        return sorted.getFirst();
    }

    public Rarity getPreviousRarity(String currentId) {
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).getId().equalsIgnoreCase(currentId)) {
                return sorted.get((i - 1 + sorted.size()) % sorted.size());
            }
        }
        return sorted.getFirst();
    }

    public boolean shouldSpawnParticles(Rarity rarity) {
        return rarity != null && rarity.getOrder() >= minParticleOrder;
    }

    public boolean shouldBroadcast(Rarity rarity) {
        return rarity != null && rarity.getOrder() >= broadcastOrder;
    }

    public int getMinParticleOrder() {
        return minParticleOrder;
    }
}
