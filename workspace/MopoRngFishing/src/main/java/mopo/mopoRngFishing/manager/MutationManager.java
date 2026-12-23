package mopo.mopoRngFishing.manager;

import agent.agentLib.RNG.RNGCodec;
import agent.agentLib.RNG.RNGManager;
import agent.agentLib.RNG.RNGPool;
import agent.agentLib.yml.AgentYaml;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.Mutation;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MutationManager {

    private final MopoRngFishing plugin;
    private final RNGManager rngManager;
    private final Map<String, Mutation> mutations = new LinkedHashMap<>();
    private RNGPool<Mutation> pool;

    public MutationManager(MopoRngFishing plugin, RNGManager rngManager) {
        this.plugin = plugin;
        this.rngManager = rngManager;
        registerCodec();
        load();
    }

    private void registerCodec() {
        rngManager.registerCodec("FISHING_MUTATION", Mutation.class, new RNGCodec<>() {
            @Override
            public void write(AgentYaml yaml, String path, Mutation value) {
                yaml.set(path + ".id", value.getId());
                yaml.set(path + ".displayName", value.getDisplayName());
                yaml.set(path + ".prefixTag", value.getPrefixTag());
                yaml.set(path + ".sellMultiplier", value.getSellMultiplier());
                yaml.set(path + ".expMultiplier", value.getExpMultiplier());
                yaml.set(path + ".weight", value.getWeight());
                yaml.set(path + ".glow", value.isGlow());
            }

            @Override
            public Mutation read(AgentYaml yaml, String path) {
                String id = yaml.getString(path + ".id");
                if (id == null) return null;
                return new Mutation(
                        id,
                        yaml.getString(path + ".displayName", id),
                        yaml.getString(path + ".prefixTag", ""),
                        yaml.getDouble(path + ".sellMultiplier", 1.0),
                        yaml.getDouble(path + ".expMultiplier", 1.0),
                        yaml.getDouble(path + ".weight", 1.0),
                        yaml.getBoolean(path + ".glow", false)
                );
            }
        });
    }

    public void load() {
        mutations.clear();
        pool = rngManager.getOrCreatePool("mutations", Mutation.class);
        pool.setLuckThreshold(plugin.getConfig().getDouble("settings.luckThreshold", 0.60));
        pool.setLuckPower(plugin.getConfig().getDouble("luck.mutationLuckPower", 1.0));
        pool.clearPool();

        ConfigurationSection section = plugin.getConfig().getConfigurationSection("mutations");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection sub = section.getConfigurationSection(key);
                if (sub == null) continue;
                Mutation m = new Mutation(
                        key,
                        sub.getString("displayName", key),
                        sub.getString("prefixTag", ""),
                        sub.getDouble("sellMultiplier", 1.0),
                        sub.getDouble("expMultiplier", 1.0),
                        sub.getDouble("weight", 1.0),
                        sub.getBoolean("glow", false)
                );
                mutations.put(m.getId(), m);
                pool.add(m, m.getWeight());
            }
        }

        if (!mutations.containsKey("none")) {
            Mutation none = new Mutation("none", "<gray>None", "", 1.0, 1.0, 75.0, false);
            mutations.put("none", none);
            pool.add(none, 75.0);
        }
        pool.save();
    }

    public Mutation rollMutation(double mutationLuck) {
        Mutation rolled = pool.drawReward(Math.max(-0.99, mutationLuck));
        return rolled != null ? rolled : getNone();
    }

    public Mutation getNone() {
        return mutations.getOrDefault("none", new Mutation("none", "<gray>None", "", 1.0, 1.0, 75.0, false));
    }

    public Mutation getMutation(String id) {
        if (id == null) return getNone();
        return mutations.getOrDefault(id.toLowerCase(), getNone());
    }

    public boolean exists(String id) {
        return id != null && mutations.containsKey(id.toLowerCase());
    }

    public Collection<Mutation> getAll() {
        return mutations.values();
    }

    public List<String> getIds() {
        return new ArrayList<>(mutations.keySet());
    }

    public String getNextMutationId(String currentForcedId) {
        List<String> list = new ArrayList<>();
        list.add(null); // random from pool
        list.addAll(mutations.keySet());
        for (int i = 0; i < list.size(); i++) {
            String candidate = list.get(i);
            if ((candidate == null && currentForcedId == null)
                    || (candidate != null && candidate.equalsIgnoreCase(currentForcedId))) {
                return list.get((i + 1) % list.size());
            }
        }
        return null;
    }

    public boolean setWeight(String id, double weight) {
        Mutation m = mutations.get(id.toLowerCase());
        if (m == null) return false;
        m.setWeight(Math.max(0.0, weight));
        pool.setWeight(m, m.getWeight());
        plugin.getConfig().set("mutations." + m.getId() + ".weight", m.getWeight());
        plugin.saveConfig();
        pool.saveAsync();
        return true;
    }

    public boolean setMultipliers(String id, double sellMult, double expMult) {
        Mutation m = mutations.get(id.toLowerCase());
        if (m == null) return false;
        m.setSellMultiplier(Math.max(0.0, sellMult));
        m.setExpMultiplier(Math.max(0.0, expMult));
        plugin.getConfig().set("mutations." + m.getId() + ".sellMultiplier", m.getSellMultiplier());
        plugin.getConfig().set("mutations." + m.getId() + ".expMultiplier", m.getExpMultiplier());
        plugin.saveConfig();
        pool.saveAsync();
        return true;
    }

    public boolean createMutation(String id, double weight, double sellMult, double expMult, boolean glow, String displayName) {
        String cleanId = LootPoolManager.sanitizeId(id);
        if (cleanId.isEmpty() || mutations.containsKey(cleanId)) {
            return false;
        }
        String name = (displayName == null || displayName.isBlank()) ? cleanId : displayName;
        String prefix = name + " ";
        Mutation m = new Mutation(cleanId, name, prefix, Math.max(0.0, sellMult), Math.max(0.0, expMult), Math.max(0.0, weight), glow);
        mutations.put(cleanId, m);
        pool.add(m, m.getWeight());
        saveMutationToConfig(m);
        plugin.saveConfig();
        pool.saveAsync();
        return true;
    }

    public boolean deleteMutation(String id) {
        if (id == null || id.equalsIgnoreCase("none")) {
            return false;
        }
        String key = id.toLowerCase();
        Mutation removed = mutations.remove(key);
        if (removed == null) {
            return false;
        }
        pool.remove(removed);
        plugin.getConfig().set("mutations." + removed.getId(), null);
        plugin.saveConfig();
        pool.saveAsync();
        return true;
    }

    public boolean editMutation(String id, String field, String value) {
        if (id == null || field == null || value == null) {
            return false;
        }
        Mutation m = mutations.get(id.toLowerCase());
        if (m == null) {
            return false;
        }
        switch (field.toLowerCase()) {
            case "weight" -> {
                double w = Math.max(0.0, Double.parseDouble(value));
                m.setWeight(w);
                pool.setWeight(m, w);
                plugin.getConfig().set("mutations." + m.getId() + ".weight", w);
            }
            case "sellmult" -> {
                double sell = Math.max(0.0, Double.parseDouble(value));
                m.setSellMultiplier(sell);
                plugin.getConfig().set("mutations." + m.getId() + ".sellMultiplier", sell);
            }
            case "expmult" -> {
                double exp = Math.max(0.0, Double.parseDouble(value));
                m.setExpMultiplier(exp);
                plugin.getConfig().set("mutations." + m.getId() + ".expMultiplier", exp);
            }
            case "displayname", "name" -> {
                m.setDisplayName(value);
                plugin.getConfig().set("mutations." + m.getId() + ".displayName", value);
            }
            case "prefix" -> {
                String prefix = value.equalsIgnoreCase("none") ? "" : value;
                m.setPrefixTag(prefix);
                plugin.getConfig().set("mutations." + m.getId() + ".prefixTag", prefix);
            }
            case "glow" -> {
                boolean glow = Boolean.parseBoolean(value);
                m.setGlow(glow);
                plugin.getConfig().set("mutations." + m.getId() + ".glow", glow);
            }
            default -> {
                return false;
            }
        }
        plugin.saveConfig();
        pool.saveAsync();
        return true;
    }

    private void saveMutationToConfig(Mutation m) {
        String base = "mutations." + m.getId();
        plugin.getConfig().set(base + ".displayName", m.getDisplayName());
        plugin.getConfig().set(base + ".prefixTag", m.getPrefixTag());
        plugin.getConfig().set(base + ".sellMultiplier", m.getSellMultiplier());
        plugin.getConfig().set(base + ".expMultiplier", m.getExpMultiplier());
        plugin.getConfig().set(base + ".weight", m.getWeight());
        plugin.getConfig().set(base + ".glow", m.isGlow());
    }

    public RNGPool<Mutation> getPool() {
        return pool;
    }
}
