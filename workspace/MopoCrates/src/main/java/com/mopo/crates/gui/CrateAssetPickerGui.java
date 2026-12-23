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

public class CrateAssetPickerGui extends PaginatedGui<String> {
    public enum AssetType {
        MODEL("Select Model"),
        IDLE_EFFECT("Select Idle Effect"),
        OPEN_EFFECT("Select Open Effect"),
        WIN_EFFECT("Select Win Effect"),
        ANIMATION("Select Animation");

        public final String title;
        AssetType(String title) { this.title = title; }
    }

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };

    private final MopoCratesPlugin plugin;
    private final CrateDefinition crate;
    private final AssetType type;

    public CrateAssetPickerGui(MopoCratesPlugin plugin, CrateDefinition crate, AssetType type) {
        super(54, "<aqua><bold>" + type.title + " <dark_gray>• <yellow>" + crate.id);
        this.plugin = plugin;
        this.crate = crate;
        this.type = type;
    }

    @Override
    protected List<String> getEntries(Player player) {
        List<String> ids = new ArrayList<>();
        switch (type) {
            case MODEL -> plugin.registry().getModels().forEach(m -> ids.add(m.id));
            case IDLE_EFFECT, OPEN_EFFECT, WIN_EFFECT -> plugin.registry().getEffects().forEach(e -> ids.add(e.id));
            case ANIMATION -> plugin.registry().getAnimations().forEach(a -> ids.add(a.id));
        }
        ids.sort(Comparator.naturalOrder());
        if (type != AssetType.MODEL) ids.add(0, "");
        return ids;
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
        setItem(45, CreateItem.createItem(Material.ARROW, "<yellow>← Back to Crate"),
                e -> new CrateEditorGui(plugin, crate).open(player));
    }

    @Override
    protected ItemStack renderEntry(Player player, String id) {
        if (id.isEmpty()) {
            return CreateItem.createItem(Material.GRAY_DYE, "<gray>None (Disabled)",
                    "<gray>Click to clear this slot.");
        }
        String current = switch (type) {
            case MODEL -> crate.modelId;
            case IDLE_EFFECT -> crate.idleEffectId;
            case OPEN_EFFECT -> crate.openEffectId;
            case WIN_EFFECT -> crate.winEffectId;
            case ANIMATION -> crate.animationId;
        };
        boolean selected = id.equalsIgnoreCase(current);
        Material mat = switch (type) {
            case MODEL -> Material.ARMOR_STAND;
            case IDLE_EFFECT, OPEN_EFFECT, WIN_EFFECT -> Material.BLAZE_POWDER;
            case ANIMATION -> Material.NETHER_STAR;
        };
        ItemStack item = CreateItem.createItem(mat, (selected ? "<green>✔ " : "<yellow>") + id,
                selected ? "<green>Currently selected" : "<green>Left-Click <gray>to select",
                "<aqua>Right-Click <gray>to preview in world");
        if (selected) CreateItem.glowItem(item, true);
        return item;
    }

    @Override
    protected void onEntryClick(Player player, String id, InventoryClickEvent event) {
        if (event.isRightClick() && !id.isEmpty()) {
            var loc = player.getLocation().clone().add(player.getLocation().getDirection().setY(0).normalize().multiply(3.0));
            switch (type) {
                case MODEL -> plugin.registry().getModel(id).ifPresent(m ->
                        plugin.renderer().spawnPreview(player, m, loc, plugin.previewDurationTicks()));
                case IDLE_EFFECT, OPEN_EFFECT, WIN_EFFECT -> plugin.effectPlayer().playEffectBurst(id, loc, player);
                case ANIMATION -> plugin.openingService().previewAnimation(player, crate.modelId, id, loc);
            }
            Messages.send(player, "<aqua>Previewing <yellow>" + id + "<aqua>!");
            return;
        }
        switch (type) {
            case MODEL -> {
                crate.modelId = id;
                plugin.renderer().respawnByCrateId(crate.id);
            }
            case IDLE_EFFECT -> crate.idleEffectId = id;
            case OPEN_EFFECT -> crate.openEffectId = id;
            case WIN_EFFECT -> crate.winEffectId = id;
            case ANIMATION -> crate.animationId = id;
        }
        plugin.registry().putCrate(crate);
        plugin.dataStore().saveCrateAsync(crate);
        Messages.send(player, "<green>Selected <yellow>" + (id.isEmpty() ? "None" : id) + "<green>!");
        new CrateEditorGui(plugin, crate).open(player);
    }
}
