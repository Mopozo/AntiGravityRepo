package com.mopo.crates.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.model.CrateAnimationDef;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateEffectDef;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.storage.CrateDataStore;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Raw UTF-8 JSON plugin messaging bridge ({@code mopocrates:plugin_bridge})
 * connecting MopoEssentials Crate Studio to MopoCrates.
 */
public class CrateBridgeHandler implements PluginMessageListener {
    public static final String CHANNEL = "mopocrates:plugin_bridge";
    public static final String ADMIN_PERM = "mopocrates.admin";

    private final MopoCratesPlugin plugin;
    private final Map<UUID, Long> lastGiveKeyMs = new ConcurrentHashMap<>();

    public CrateBridgeHandler(MopoCratesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel)) return;

        JsonObject res = new JsonObject();
        res.addProperty("bridge", "paper");
        try {
            JsonObject req = JsonParser.parseString(new String(message, StandardCharsets.UTF_8)).getAsJsonObject();
            String action = req.has("action") ? req.get("action").getAsString() : "";
            boolean isAdmin = player.hasPermission(ADMIN_PERM);

            if ("ping".equals(action)) {
                res.addProperty("action", "pong");
                res.addProperty("ok", true);
                res.addProperty("can_edit", isAdmin);
                res.addProperty("crates_count", plugin.registry().getCrates().size());
                res.addProperty("models_count", plugin.registry().getModels().size());
                res.addProperty("effects_count", plugin.registry().getEffects().size());
                res.addProperty("animations_count", plugin.registry().getAnimations().size());
                res.addProperty("message", isAdmin ? "MopoCrates bridge connected." : "Connected (read-only).");
                send(player, res);
                return;
            }

            if (!isAdmin) {
                res.addProperty("ok", false);
                res.addProperty("can_edit", false);
                res.addProperty("message", "Missing permission: " + ADMIN_PERM);
                send(player, res);
                return;
            }

            switch (action) {
                case "list_all" -> sendListAll(player, res);
                case "get_crate" -> {
                    String id = str(req, "id");
                    Optional<CrateDefinition> c = plugin.registry().getCrate(id);
                    res.addProperty("action", "crate_data");
                    res.addProperty("ok", c.isPresent());
                    if (c.isPresent()) res.addProperty("json", CrateDataStore.GSON.toJson(c.get()));
                    else res.addProperty("message", "Crate not found: " + id);
                    send(player, res);
                }
                case "save_crate" -> {
                    CrateDefinition c = CrateDataStore.GSON.fromJson(str(req, "json"), CrateDefinition.class);
                    if (c != null) {
                        plugin.registry().putCrate(c);
                        plugin.dataStore().saveCrateAsync(c);
                        plugin.renderer().respawnByCrateId(c.id);
                        res.addProperty("ok", true);
                        res.addProperty("message", "Saved crate: " + c.id);
                        sendListAll(player, new JsonObject());
                    } else {
                        res.addProperty("ok", false);
                        res.addProperty("message", "Invalid crate JSON.");
                    }
                    send(player, res);
                }
                case "delete_crate" -> {
                    String id = str(req, "id");
                    CrateDefinition rem = plugin.registry().removeCrate(id);
                    if (rem != null) plugin.dataStore().deleteCrateAsync(rem.id);
                    res.addProperty("ok", rem != null);
                    res.addProperty("message", rem != null ? "Deleted crate: " + rem.id : "Crate not found: " + id);
                    send(player, res);
                }
                case "get_model" -> {
                    String id = str(req, "id");
                    Optional<CrateModelDef> m = plugin.registry().getModel(id);
                    res.addProperty("action", "model_data");
                    res.addProperty("ok", m.isPresent());
                    if (m.isPresent()) res.addProperty("json", CrateDataStore.GSON.toJson(m.get()));
                    else res.addProperty("message", "Model not found: " + id);
                    send(player, res);
                }
                case "save_model" -> {
                    CrateModelDef m = CrateDataStore.GSON.fromJson(str(req, "json"), CrateModelDef.class);
                    if (m != null) {
                        plugin.registry().putModel(m);
                        plugin.dataStore().saveModelAsync(m);
                        plugin.renderer().respawnByModelId(m.id);
                        res.addProperty("ok", true);
                        res.addProperty("message", "Saved model: " + m.id);
                        sendListAll(player, new JsonObject());
                    } else {
                        res.addProperty("ok", false);
                        res.addProperty("message", "Invalid model JSON.");
                    }
                    send(player, res);
                }
                case "delete_model" -> {
                    String id = str(req, "id");
                    CrateModelDef rem = plugin.registry().removeModel(id);
                    if (rem != null) {
                        plugin.dataStore().deleteModelAsync(rem.id);
                        sendListAll(player, new JsonObject());
                    }
                    res.addProperty("ok", rem != null);
                    res.addProperty("message", rem != null ? "Deleted model: " + rem.id : "Model not found.");
                    send(player, res);
                }
                case "get_effect" -> {
                    String id = str(req, "id");
                    Optional<CrateEffectDef> e = plugin.registry().getEffect(id);
                    res.addProperty("action", "effect_data");
                    res.addProperty("ok", e.isPresent());
                    if (e.isPresent()) res.addProperty("json", CrateDataStore.GSON.toJson(e.get()));
                    else res.addProperty("message", "Effect not found: " + id);
                    send(player, res);
                }
                case "save_effect" -> {
                    CrateEffectDef e = CrateDataStore.GSON.fromJson(str(req, "json"), CrateEffectDef.class);
                    if (e != null) {
                        plugin.registry().putEffect(e);
                        plugin.dataStore().saveEffectAsync(e);
                        res.addProperty("ok", true);
                        res.addProperty("message", "Saved effect: " + e.id);
                        sendListAll(player, new JsonObject());
                    } else {
                        res.addProperty("ok", false);
                        res.addProperty("message", "Invalid effect JSON.");
                    }
                    send(player, res);
                }
                case "delete_effect" -> {
                    String id = str(req, "id");
                    CrateEffectDef rem = plugin.registry().removeEffect(id);
                    if (rem != null) {
                        plugin.dataStore().deleteEffectAsync(rem.id);
                        sendListAll(player, new JsonObject());
                    }
                    res.addProperty("ok", rem != null);
                    res.addProperty("message", rem != null ? "Deleted effect: " + rem.id : "Effect not found.");
                    send(player, res);
                }
                case "get_animation" -> {
                    String id = str(req, "id");
                    Optional<CrateAnimationDef> a = plugin.registry().getAnimation(id);
                    res.addProperty("action", "animation_data");
                    res.addProperty("ok", a.isPresent());
                    if (a.isPresent()) res.addProperty("json", CrateDataStore.GSON.toJson(a.get()));
                    else res.addProperty("message", "Animation not found: " + id);
                    send(player, res);
                }
                case "save_animation" -> {
                    CrateAnimationDef a = CrateDataStore.GSON.fromJson(str(req, "json"), CrateAnimationDef.class);
                    if (a != null) {
                        plugin.registry().putAnimation(a);
                        plugin.dataStore().saveAnimationAsync(a);
                        res.addProperty("ok", true);
                        res.addProperty("message", "Saved animation: " + a.id);
                        sendListAll(player, new JsonObject());
                    } else {
                        res.addProperty("ok", false);
                        res.addProperty("message", "Invalid animation JSON.");
                    }
                    send(player, res);
                }
                case "delete_animation" -> {
                    String id = str(req, "id");
                    CrateAnimationDef rem = plugin.registry().removeAnimation(id);
                    if (rem != null) {
                        plugin.dataStore().deleteAnimationAsync(rem.id);
                        sendListAll(player, new JsonObject());
                    }
                    res.addProperty("ok", rem != null);
                    res.addProperty("message", rem != null ? "Deleted animation: " + rem.id : "Animation not found.");
                    send(player, res);
                }
                case "preview_model" -> {
                    String id = str(req, "id");
                    CrateModelDef m = plugin.registry().getModel(id).orElse(null);
                    if (m != null) {
                        var loc = player.getLocation().clone().add(player.getLocation().getDirection().setY(0).normalize().multiply(3.0));
                        plugin.renderer().spawnPreview(player, m, loc, plugin.previewDurationTicks());
                        res.addProperty("ok", true);
                        res.addProperty("message", "Spawned model preview: " + m.name);
                    } else {
                        res.addProperty("ok", false);
                        res.addProperty("message", "Model not found: " + id);
                    }
                    send(player, res);
                }
                case "preview_effect" -> {
                    String id = str(req, "id");
                    var loc = player.getLocation().clone().add(player.getLocation().getDirection().setY(0).normalize().multiply(3.0));
                    plugin.effectPlayer().playEffectBurst(id, loc, player);
                    res.addProperty("ok", true);
                    res.addProperty("message", "Played effect preview: " + id);
                    send(player, res);
                }
                case "preview_animation" -> {
                    String modelId = str(req, "modelId");
                    String animId = str(req, "id");
                    var loc = player.getLocation().clone().add(player.getLocation().getDirection().setY(0).normalize().multiply(3.0));
                    plugin.openingService().previewAnimation(player, modelId, animId, loc);
                    res.addProperty("ok", true);
                    res.addProperty("message", "Playing animation preview: " + animId);
                    send(player, res);
                }
                case "give_key" -> {
                    long now = System.currentTimeMillis();
                    Long prev = lastGiveKeyMs.put(player.getUniqueId(), now);
                    if (prev != null && (now - prev) < 150L) {
                        res.addProperty("ok", true);
                        res.addProperty("message", "Key already granted.");
                        send(player, res);
                        break;
                    }
                    String id = str(req, "id");
                    int amount = req.has("amount") ? Math.max(1, req.get("amount").getAsInt()) : 1;
                    boolean virtual = req.has("virtual") && req.get("virtual").getAsBoolean();
                    CrateDefinition c = plugin.registry().getCrate(id).orElse(null);
                    if (c != null) {
                        if (virtual) {
                            plugin.keyStorage().addKeys(player.getUniqueId(), c.id, amount);
                        } else {
                            player.getInventory().addItem(plugin.openingService().createPhysicalKey(c, amount));
                        }
                        res.addProperty("ok", true);
                        res.addProperty("message", "Gave " + amount + "x " + (virtual ? "virtual" : "physical") + " key for " + c.id);
                    } else {
                        res.addProperty("ok", false);
                        res.addProperty("message", "Crate not found: " + id);
                    }
                    send(player, res);
                }
                default -> {
                    res.addProperty("ok", false);
                    res.addProperty("message", "Unknown action: " + action);
                    send(player, res);
                }
            }
        } catch (Exception e) {
            res.addProperty("ok", false);
            res.addProperty("message", "Bridge error: " + e.getMessage());
            send(player, res);
        }
    }

    private void sendListAll(Player player, JsonObject res) {
        res.addProperty("action", "crate_list_all");
        res.addProperty("ok", true);

        JsonArray crates = new JsonArray();
        for (CrateDefinition c : plugin.registry().getCrates()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", c.id);
            o.addProperty("displayName", c.displayName);
            o.addProperty("keyMode", c.keyMode.name());
            o.addProperty("rewardsCount", c.rewards == null ? 0 : c.rewards.size());
            o.addProperty("modelId", c.modelId);
            o.addProperty("animationId", c.animationId);
            crates.add(o);
        }
        res.add("crates", crates);

        JsonArray models = new JsonArray();
        for (CrateModelDef m : plugin.registry().getModels()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", m.id);
            o.addProperty("name", m.name);
            o.addProperty("partsCount", m.parts == null ? 0 : m.parts.size());
            o.addProperty("baseBlockEnabled", m.baseBlockEnabled);
            o.addProperty("baseBlockMaterial", m.baseBlockMaterial == null ? "CHEST" : m.baseBlockMaterial);
            models.add(o);
        }
        res.add("models", models);

        JsonArray effects = new JsonArray();
        for (CrateEffectDef e : plugin.registry().getEffects()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", e.id);
            o.addProperty("name", e.name);
            o.addProperty("layersCount", e.layers == null ? 0 : e.layers.size());
            effects.add(o);
        }
        res.add("effects", effects);

        JsonArray anims = new JsonArray();
        for (CrateAnimationDef a : plugin.registry().getAnimations()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", a.id);
            o.addProperty("name", a.name);
            o.addProperty("style", a.style);
            o.addProperty("durationTicks", a.durationTicks);
            anims.add(o);
        }
        res.add("animations", anims);
        send(player, res);
    }

    private void send(Player player, JsonObject obj) {
        if (player.isOnline()) {
            player.sendPluginMessage(plugin, CHANNEL, obj.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String str(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : "";
    }
}
