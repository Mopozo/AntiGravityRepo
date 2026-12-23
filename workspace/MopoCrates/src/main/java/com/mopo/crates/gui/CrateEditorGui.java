package com.mopo.crates.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.model.CrateDefinition;
import com.mopo.crates.model.CrateModelDef;
import com.mopo.crates.model.PlacedCrate;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class CrateEditorGui extends AgentGui {
    private final MopoCratesPlugin plugin;
    private final CrateDefinition crate;

    public CrateEditorGui(MopoCratesPlugin plugin, CrateDefinition crate) {
        super(54, "<gold><bold>Edit Crate <dark_gray>• <yellow>" + crate.id);
        this.plugin = plugin;
        this.crate = crate;
    }

    @Override
    public void build(Player player) {
        fillBorder(CreateItem.blackGlass());

        // Display name
        setItem(10, CreateItem.createItem(Material.NAME_TAG, "<yellow>Display Name",
                "<gray>Current: " + crate.displayName,
                "", "<green>Click to rename via chat"), e -> {
            player.closeInventory();
            plugin.chatPrompts().prompt(player, "<yellow>Enter new MiniMessage display name:", raw -> {
                crate.displayName = raw;
                saveAndRefresh(player, "<green>Updated display name!");
            }, () -> new CrateEditorGui(plugin, crate).open(player));
        });

        // Key mode
        setItem(11, CreateItem.createItem(Material.TRIPWIRE_HOOK, "<gold>Key Mode: <yellow>" + crate.keyMode.name(),
                "<gray>Modes: PHYSICAL, VIRTUAL, BOTH, FREE",
                "", "<green>Click to cycle key mode"), e -> {
            crate.keyMode = crate.keyMode.next();
            saveAndRefresh(player, "<green>Key mode set to <yellow>" + crate.keyMode.name());
        });

        // Key material & name
        Material km = Material.matchMaterial(crate.keyMaterial == null ? "TRIPWIRE_HOOK" : crate.keyMaterial.toUpperCase(Locale.ROOT));
        if (km == null || km.isAir()) km = Material.TRIPWIRE_HOOK;
        setItem(12, CreateItem.createItem(km, "<gold>Key Appearance",
                "<gray>Material: <yellow>" + crate.keyMaterial,
                "<gray>Name: " + crate.keyDisplayName,
                "<gray>Glow: " + (crate.keyGlow ? "<green>ON" : "<red>OFF"),
                "",
                "<green>Left-Click <gray>with item on cursor to set material",
                "<yellow>Right-Click <gray>to toggle glow",
                "<aqua>Shift-Click <gray>to rename key"), e -> {
            if (e.isShiftClick()) {
                player.closeInventory();
                plugin.chatPrompts().prompt(player, "<yellow>Enter new key MiniMessage name:", raw -> {
                    crate.keyDisplayName = raw;
                    saveAndRefresh(player, "<green>Updated key name!");
                }, () -> new CrateEditorGui(plugin, crate).open(player));
                return;
            }
            if (e.isRightClick()) {
                crate.keyGlow = !crate.keyGlow;
                saveAndRefresh(player, "<green>Key glow: " + (crate.keyGlow ? "<green>ON" : "<red>OFF"));
                return;
            }
            ItemStack cursor = e.getCursor();
            if (cursor != null && !cursor.getType().isAir()) {
                crate.keyMaterial = cursor.getType().name();
                saveAndRefresh(player, "<green>Key material set to <yellow>" + crate.keyMaterial);
            } else {
                Messages.send(player, "<yellow>Hold an item on your cursor to set key material, or Shift-Click to rename.");
            }
        });

        // Cooldown
        setItem(13, CreateItem.createItem(Material.CLOCK, "<aqua>Cooldown: <yellow>" + crate.cooldownSeconds + "s",
                "<gray>Cooldown between openings (0 = none).",
                "", "<green>Click to set seconds via chat"), e -> {
            player.closeInventory();
            plugin.chatPrompts().promptInt(player, "<yellow>Enter cooldown in seconds (0 or more):", val -> {
                crate.cooldownSeconds = Math.max(0, val);
                saveAndRefresh(player, "<green>Cooldown set to <yellow>" + crate.cooldownSeconds + "s");
            }, () -> new CrateEditorGui(plugin, crate).open(player));
        });

        // Hologram
        setItem(14, CreateItem.createItem(Material.OAK_SIGN, "<light_purple>Hologram: " + (crate.hologramEnabled ? "<green>ON" : "<red>OFF"),
                "<gray>Offset Y: <yellow>" + crate.hologramOffsetY,
                "<gray>Lines: <white>" + crate.hologramLines.size(),
                "",
                "<green>Left-Click <gray>to toggle",
                "<yellow>Right-Click <gray>to edit Y offset"), e -> {
            if (e.isRightClick()) {
                player.closeInventory();
                plugin.chatPrompts().promptDouble(player, "<yellow>Enter hologram Y offset (e.g. 2.35):", val -> {
                    crate.hologramOffsetY = val;
                    plugin.renderer().respawnByCrateId(crate.id);
                    saveAndRefresh(player, "<green>Hologram offset updated!");
                }, () -> new CrateEditorGui(plugin, crate).open(player));
            } else {
                crate.hologramEnabled = !crate.hologramEnabled;
                plugin.renderer().respawnByCrateId(crate.id);
                saveAndRefresh(player, "<green>Hologram toggled!");
            }
        });

        // Rewards Editor
        setItem(16, CreateItem.createItem(Material.CHEST, "<green><bold>Edit Rewards",
                "<gray>Total Rewards: <yellow>" + crate.rewards.size(),
                "<gray>Total Weight: <aqua>" + String.format(Locale.US, "%.1f", crate.totalWeight()),
                "", "<green>Click to open Rewards Editor"),
                e -> new CrateRewardsGui(plugin, crate).open(player));

        // Asset Pickers Row
        setItem(20, CreateItem.createItem(Material.ARMOR_STAND, "<aqua><bold>Crate Model",
                "<gray>Selected: <yellow>" + crate.modelId,
                "", "<green>Click to pick a Display Entity model"),
                e -> new CrateAssetPickerGui(plugin, crate, CrateAssetPickerGui.AssetType.MODEL).open(player));

        setItem(21, CreateItem.createItem(Material.BLAZE_POWDER, "<gold><bold>Idle Effect",
                "<gray>Selected: <yellow>" + crate.idleEffectId,
                "", "<green>Click to pick idle particle effect"),
                e -> new CrateAssetPickerGui(plugin, crate, CrateAssetPickerGui.AssetType.IDLE_EFFECT).open(player));

        setItem(22, CreateItem.createItem(Material.ENDER_PEARL, "<light_purple><bold>Open Effect",
                "<gray>Selected: <yellow>" + crate.openEffectId,
                "", "<green>Click to pick open particle effect"),
                e -> new CrateAssetPickerGui(plugin, crate, CrateAssetPickerGui.AssetType.OPEN_EFFECT).open(player));

        setItem(23, CreateItem.createItem(Material.FIREWORK_STAR, "<yellow><bold>Win Effect",
                "<gray>Selected: <yellow>" + crate.winEffectId,
                "", "<green>Click to pick reveal/win effect"),
                e -> new CrateAssetPickerGui(plugin, crate, CrateAssetPickerGui.AssetType.WIN_EFFECT).open(player));

        setItem(24, CreateItem.createItem(Material.NETHER_STAR, "<aqua><bold>Opening Animation",
                "<gray>Selected: <yellow>" + crate.animationId,
                "", "<green>Click to pick opening animation"),
                e -> new CrateAssetPickerGui(plugin, crate, CrateAssetPickerGui.AssetType.ANIMATION).open(player));

        // Actions Row
        setItem(30, CreateItem.createItem(Material.EMERALD, "<green>Give Physical Key",
                "<gray>Gives you 1 physical key for this crate."), e -> {
            player.getInventory().addItem(plugin.openingService().createPhysicalKey(crate, 1));
            Messages.send(player, "<green>Gave you 1 physical key for " + crate.displayName + "<green>.");
        });

        setItem(31, CreateItem.createItem(Material.ECHO_SHARD, "<aqua>Give Virtual Key",
                "<gray>Adds 1 virtual key to your balance."), e -> {
            plugin.keyStorage().addKeys(player.getUniqueId(), crate.id, 1);
            Messages.send(player, "<green>Added 1 virtual key for " + crate.displayName + "<green>.");
        });

        setItem(32, CreateItem.createItem(Material.BEACON, "<gold>Place Crate Here",
                "<gray>Spawns this crate's Display Entity",
                "<gray>model at your current block location."), e -> {
            plugin.placeCrateAt(crate.id, player.getLocation());
            Messages.send(player, "<green>Placed " + crate.displayName + " <green>at your location!");
        });

        setItem(33, CreateItem.createItem(Material.SPYGLASS, "<light_purple>Preview In World",
                "<gray>Spawns a temporary 15s preview",
                "<gray>of the crate model 3 blocks ahead."), e -> {
            CrateModelDef model = plugin.registry().getModel(crate.modelId).orElse(null);
            if (model == null) {
                Messages.send(player, "<red>Model not found: " + crate.modelId);
                return;
            }
            var loc = player.getLocation().clone().add(player.getLocation().getDirection().setY(0).normalize().multiply(3.0));
            plugin.renderer().spawnPreview(player, model, loc, plugin.previewDurationTicks());
            Messages.send(player, "<aqua>Spawned preview of <yellow>" + model.name + "<aqua>!");
        });

        // Bottom Navigation
        setItem(45, CreateItem.createItem(Material.ARROW, "<yellow>← Back to Crates",
                "<gray>Return to the crate browser."),
                e -> new CrateBrowserGui(plugin).open(player));

        setItem(49, CreateItem.createItem(Material.BOOK, "<aqua>Preview Rewards",
                "<gray>Open the player-facing reward preview."),
                e -> new CrateRewardPreviewGui(plugin, crate).open(player));

        setItem(53, CreateItem.createItem(Material.BARRIER, "<red><bold>Delete Crate",
                "<gray>Shift-Right-Click to permanently delete."), e -> {
            if (!e.isShiftClick() || !e.isRightClick()) {
                Messages.send(player, "<red>Shift-Right-Click to confirm deleting <yellow>" + crate.id + "<red>.");
                return;
            }
            plugin.registry().removeCrate(crate.id);
            plugin.dataStore().deleteCrateAsync(crate.id);
            List<String> toRemove = new ArrayList<>();
            for (PlacedCrate p : plugin.registry().getPlacedCrates()) {
                if (p.crateId.equalsIgnoreCase(crate.id)) toRemove.add(p.id);
            }
            for (String pid : toRemove) {
                plugin.registry().removePlacedCrate(pid);
                plugin.renderer().removePlacedPermanently(pid);
            }
            plugin.dataStore().savePlacedCratesAsync(plugin.registry());
            Messages.send(player, "<red>Deleted crate <yellow>" + crate.id + "<red>.");
            new CrateBrowserGui(plugin).open(player);
        });
    }

    private void saveAndRefresh(Player player, String msg) {
        plugin.registry().putCrate(crate);
        plugin.dataStore().saveCrateAsync(crate);
        Messages.send(player, msg);
        new CrateEditorGui(plugin, crate).open(player);
    }
}
