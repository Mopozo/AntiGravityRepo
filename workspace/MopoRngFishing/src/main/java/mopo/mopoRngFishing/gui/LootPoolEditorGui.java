package mopo.mopoRngFishing.gui;

import agent.agentLib.gui.PaginatedGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.FishingDrop;
import mopo.mopoRngFishing.model.Mutation;
import mopo.mopoRngFishing.model.Rarity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class LootPoolEditorGui extends PaginatedGui<FishingDrop> {

    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final MopoRngFishing plugin;

    public LootPoolEditorGui(MopoRngFishing plugin) {
        super(54, "<red><bold>Admin: Loot Pool Editor</bold></red>");
        this.plugin = plugin;
        onPlayerInventoryClick(event -> {
            if (!(event.getWhoClicked() instanceof Player player)) return;
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;
            ItemStack copy = clicked.clone();
            copy.setAmount(1);
            String newId = plugin.getLootPoolManager().generateUniqueId(copy);
            FishingDrop drop = new FishingDrop(newId, copy, 10.0, 50.0, 25.0, "common", null);
            plugin.getLootPoolManager().addDrop(drop);
            Messages.send(player, "<green>Added <white>" + newId + "<green> to the fishing loot pool!");
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.3f);
            new DropAttributeEditorGui(plugin, drop).open(player);
        });
    }

    @Override
    protected List<FishingDrop> getEntries(Player player) {
        return plugin.getLootPoolManager().getAllDropsSorted();
    }

    @Override
    protected int[] getContentSlots() {
        return CONTENT_SLOTS;
    }

    @Override
    protected ItemStack renderEntry(Player player, FishingDrop drop) {
        Rarity rarity = plugin.getRarityManager().getRarity(drop.getRarityId());
        double baseChance = plugin.getLootPoolManager().getBaseChance(drop) * 100.0;
        String mutDisplay = drop.getForcedMutationId() == null
                ? "<aqua>Random Pool"
                : plugin.getMutationManager().getMutation(drop.getForcedMutationId()).getDisplayName();

        ItemStack icon = drop.getItem();
        icon.setAmount(1);
        List<Component> lore = new ArrayList<>();
        lore.add(Messages.simpleComponent("<i:false><dark_gray>ID: <white>" + drop.getId()));
        lore.add(Messages.simpleComponent("<i:false><gray>Weight: <white>" + Messages.numberFormat(drop.getWeight()) + " <dark_gray>(" + String.format("%.2f%%", baseChance) + ")"));
        lore.add(Messages.simpleComponent("<i:false><gray>Sell Value: <gold>" + plugin.getEconomyManager().format(drop.getSellValue())));
        lore.add(Messages.simpleComponent("<i:false><gray>EXP Reward: <light_purple>" + Messages.numberFormat(drop.getExpReward())));
        lore.add(Messages.simpleComponent("<i:false><gray>Rarity: " + rarity.getDisplayName()));
        lore.add(Messages.simpleComponent("<i:false><gray>Mutation: " + mutDisplay));
        lore.add(Messages.simpleComponent("<i:false>"));
        lore.add(Messages.simpleComponent("<i:false><yellow>Left-Click <gray>to edit attributes"));
        lore.add(Messages.simpleComponent("<i:false><red>Shift-Right-Click <gray>to delete"));
        icon.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        return icon;
    }

    @Override
    protected void onEntryClick(Player player, FishingDrop entry, InventoryClickEvent event) {
        if (event.getClick() == ClickType.SHIFT_RIGHT) {
            plugin.getLootPoolManager().removeDrop(entry.getId());
            Messages.send(player, "<red>Removed <white>" + entry.getId() + "<red> from the loot pool.");
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.6f, 1.0f);
            refresh(player);
            return;
        }
        new DropAttributeEditorGui(plugin, entry).open(player);
    }

    @Override
    protected void buildBackground(Player player) {
        fillBorder(CreateItem.blackGlass());
    }

    @Override
    protected void buildControls(Player player) {
        setItem(45, CreateItem.createItem(Material.BARRIER, "<red>Back to Hub"), e -> new FishingHubGui(plugin).open(player));

        setItem(47, CreateItem.createItem(
                Material.EMERALD,
                "<green><bold>Add Held Item",
                List.of("<gray>Adds your main-hand item to", "<gray>the pool and opens its editor.", "", "<dark_gray>(Tip: You can also click any item", "<dark_gray>in your inventory below!)")
        ), e -> {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) {
                Messages.send(player, "<red>Hold an item in your main hand first.");
                return;
            }
            ItemStack copy = hand.clone();
            copy.setAmount(1);
            String newId = plugin.getLootPoolManager().generateUniqueId(copy);
            FishingDrop drop = new FishingDrop(newId, copy, 10.0, 50.0, 25.0, "common", null);
            plugin.getLootPoolManager().addDrop(drop);
            new DropAttributeEditorGui(plugin, drop).open(player);
        });

        setItem(51, CreateItem.createItem(
                Material.WRITABLE_BOOK,
                "<aqua>Pool Info",
                List.of(
                        "<gray>Total Weight: <white>" + Messages.numberFormat(plugin.getLootPoolManager().getTotalWeight()),
                        "<gray>Luck Threshold: <white>" + plugin.getLootPoolManager().getPool().getLuckThreshold(),
                        "<gray>Total Drops: <white>" + plugin.getLootPoolManager().getAllDropsSorted().size()
                )
        ));

        setItem(53, CreateItem.createItem(
                Material.LIME_DYE,
                "<green>Save Pool",
                List.of("<gray>Force-save RNGPool & BufferManager now.")
        ), e -> {
            plugin.getLootPoolManager().save();
            Messages.send(player, "<green>Fishing loot pool saved.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.5f);
        });
    }
}
