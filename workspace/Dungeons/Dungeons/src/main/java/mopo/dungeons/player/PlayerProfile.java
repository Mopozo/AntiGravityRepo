package mopo.dungeons.player;

import agent.agentLib.yml.AgentYaml;

import java.io.File;
import java.util.UUID;

/**
 * Dirty-tracked player profile backed by the live {@link AgentYaml} document so
 * unknown keys added by other modules or contributors are ALWAYS preserved on save.
 *
 * <p>MULTI-AI RULE: Store module-specific player data under {@code features.<feature_id>.*}
 * on {@link #yaml()} and call {@link #markDirty()}.</p>
 */
public final class PlayerProfile {
    private final UUID uuid;
    private final AgentYaml yaml;
    private volatile boolean dirty;

    public PlayerProfile(UUID uuid, AgentYaml yaml) {
        this.uuid = uuid;
        this.yaml = yaml;
        this.dirty = false;
    }

    public UUID getUuid() {
        return uuid;
    }

    public AgentYaml yaml() {
        return yaml;
    }

    public String getLastKnownName() {
        return yaml.getString("player.name", "");
    }

    public void setLastKnownName(String name) {
        if (name == null || name.equals(getLastKnownName())) {
            return;
        }
        yaml.set("player.name", name);
        markDirty();
    }

    public int getDungeonsCompleted() {
        return yaml.getInt("stats.dungeons-completed", 0);
    }

    public void setDungeonsCompleted(int count) {
        yaml.set("stats.dungeons-completed", Math.max(0, count));
        markDirty();
    }

    public void incrementDungeonsCompleted() {
        setDungeonsCompleted(getDungeonsCompleted() + 1);
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public void clearDirty() {
        this.dirty = false;
    }

    public void saveAsync(File file) {
        clearDirty();
        yaml.saveAsync(file);
    }

    public void saveSync(File file) {
        clearDirty();
        yaml.saveSync(file);
    }
}
