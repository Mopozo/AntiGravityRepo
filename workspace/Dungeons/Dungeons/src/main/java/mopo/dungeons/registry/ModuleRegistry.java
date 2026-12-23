package mopo.dungeons.registry;

import mopo.dungeons.DungeonsPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Ordered registry for {@link DungeonModule} instances with exception-isolated lifecycle hooks.
 */
public final class ModuleRegistry {
    private final Map<String, DungeonModule> modules = new LinkedHashMap<>();

    public void register(DungeonModule module) {
        String id = module.id();
        if (modules.containsKey(id)) {
            throw new IllegalArgumentException("DungeonModule already registered with id: " + id);
        }
        modules.put(id, module);
    }

    public Optional<DungeonModule> get(String id) {
        return Optional.ofNullable(modules.get(id));
    }

    public Collection<DungeonModule> all() {
        return Collections.unmodifiableCollection(modules.values());
    }

    public int size() {
        return modules.size();
    }

    public List<String> ids() {
        return List.copyOf(modules.keySet());
    }

    public void enableAll(DungeonsPlugin plugin) {
        for (DungeonModule module : modules.values()) {
            try {
                module.onEnable(plugin);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Failed to enable module '" + module.id() + "'", t);
            }
        }
    }

    public void reloadAll(DungeonsPlugin plugin) {
        for (DungeonModule module : modules.values()) {
            try {
                module.onReload(plugin);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Failed to reload module '" + module.id() + "'", t);
            }
        }
    }

    public void disableAll(DungeonsPlugin plugin) {
        List<DungeonModule> ordered = new ArrayList<>(modules.values());
        Collections.reverse(ordered);
        for (DungeonModule module : ordered) {
            try {
                module.onDisable(plugin);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Failed to disable module '" + module.id() + "'", t);
            }
        }
    }
}
