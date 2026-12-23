package com.mopo.crates.api;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Functional hook allowing external plugins to register custom particle/sound effects.
 */
@FunctionalInterface
public interface CustomEffectHandler {
    void play(Location center, int tick, List<Player> viewers);
}
