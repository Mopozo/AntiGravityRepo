package com.mopo.crates.api;

import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateReward;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;

import java.util.Map;

/**
 * Functional hook allowing external plugins to register fully custom crate opening animations.
 */
@FunctionalInterface
public interface CustomAnimationPlayer {
    /**
     * Called every animation tick (or once at start if {@code onComplete} is driven externally).
     * Return {@code true} when the animation is finished and the reward should be finalized,
     * or drive {@code onComplete.run()} manually after scheduling async/sync tasks.
     */
    boolean tick(Player player,
                 CrateDefinition crate,
                 CrateReward reward,
                 Location location,
                 Map<String, Display> partDisplays,
                 int elapsedTicks,
                 Runnable triggerRevealEffect,
                 Runnable onComplete);
}
