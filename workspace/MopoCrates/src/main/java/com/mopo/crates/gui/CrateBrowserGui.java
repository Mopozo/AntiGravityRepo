package com.mopo.crates.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import com.mopo.crates.MopoCratesPlugin;
import com.mopo.crates.model.CrateDefinition;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class CrateBrowserGui extends PaginatedGui<CrateDefinition> {
    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final MopoCratesPlugin plugin;

    public CrateBrowserGui(MopoCratesPlugin plugin) {
        super(54, "<gold><bold>MopoCrates <dark_gray>• <gray>All Crates");
        this.plugin = plugin;
    }

    @Override
    protected List<CrateDefinition> getEntries(Player player) {
        List<CrateDefinition> list = new ArrayList<>(plugin.registry().getCrates());
        list.sort(Comparator.comparing(c -> c.id));
        return list;
    }

    @Override
    protected int[] getContentSlots() {
        return SLOTS;
    }

    @Override
    protected void buildBackground(Player player) {
        fillBorder(CreateItem.blackGlass());
    }

    @Override
    protected void buildControls(Player player) {
        setItem(46, CreateItem.createItem(Material.LIME_DYE, "<green><bold>+ Create New Crate",
                "<gray>Click to type a new crate ID in chat."), e -> {
            player.closeInventory();
            plugin.chatPrompts().prompt(player, "<yellow>Enter the new crate ID (letters, numbers, _):", raw -> {
                String id = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_\\-]", "_");
                if (id.isEmpty()) {
                    Messages.send(player, "<red>Invalid crate ID.");
                    return;
                }
                if (plugin.registry().getCrate(id).isPresent()) {
                    Messages.send(player, "<red>A crate with ID <yellow>" + id + " <red>already exists!");
                    return;
                }
                CrateDefinition created = new CrateDefinition(id, "<gold><bold>" + id);
                plugin.registry().putCrate(created);
                plugin.dataStore().saveCrateAsync(created);
                Messages.send(player, "<green>Created crate <yellow>" + id + "<green>!");
                new CrateEditorGui(plugin, created).open(player);
            }, () -> new CrateBrowserGui(plugin).open(player));
        });

        setItem(52, CreateItem.createItem(Material.COMPASS, "<aqua>Reload Crates",
                "<gray>Reloads crates, models, effects,",
                "<gray>and animations from disk."), e -> {
            plugin.reloadAll();
            Messages.send(player, "<green>Reloaded MopoCrates!");
            refresh(player);
        });
    }

    @Override
    protected ItemStack renderEntry(Player player, CrateDefinition c) {
        Material icon = Material.matchMaterial(c.keyMaterial == null ? "CHEST" : c.keyMaterial.toUpperCase(Locale.ROOT));
        if (icon == null || icon.isAir()) icon = Material.CHEST;
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>ID: <gray>" + c.id);
        lore.add("<gray>Key Mode: <yellow>" + c.keyMode.name());
        lore.add("<gray>Model: <aqua>" + c.modelId);
        lore.add("<gray>Animation: <light_purple>" + c.animationId);
        lore.add("<gray>Rewards: <green>" + c.rewards.size());
        lore.add("");
        lore.add("<green>Left-Click <gray>to edit crate");
        lore.add("<yellow>Right-Click <gray>to preview rewards");
        return CreateItem.createItem(icon, c.displayName, lore);
    }

    @Override
    protected void onEntryClick(Player player, CrateDefinition entry, InventoryClickEvent event) {
        if (event.isRightClick()) {
            new CrateRewardPreviewGui(plugin, entry).open(player);
        } else {
            new CrateEditorGui(plugin, entry).open(player);
        }
    }
}
