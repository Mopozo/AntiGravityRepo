package mopo.dungeons.registry;

import mopo.dungeons.DungeonsPlugin;

/**
 * Contract for modular Dungeons features so multiple developers/AIs can add
 * isolated gameplay systems without colliding inside {@link DungeonsPlugin}.
 */
public interface DungeonModule {
    String id();

    void onEnable(DungeonsPlugin plugin);

    default void onReload(DungeonsPlugin plugin) {
    }

    default void onDisable(DungeonsPlugin plugin) {
    }
}
