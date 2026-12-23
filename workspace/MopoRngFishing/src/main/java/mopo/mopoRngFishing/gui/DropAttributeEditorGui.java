package mopo.mopoRngFishing.gui;

import agent.agentLib.AgentLib;
import agent.agentLib.gui.AgentGui;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import agent.agentLib.particles.ParticleAnimations;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.FishingDrop;
import mopo.mopoRngFishing.model.Mutation;
import mopo.mopoRngFishing.model.Rarity;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class DropAttributeEditorGui extends AgentGui {

    private final MopoRngFishing plugin;
    private final FishingDrop drop;

    public DropAttributeEditorGui(MopoRngFishing plugin, FishingDrop drop) {
        super(45, "<gold><bold>Edit Drop: </bold></gold><white>" + drop.getId());
        this.plugin = plugin;
        this.drop = drop;
    }

    @Override
    public void build(Player player) {
        fillBorder(CreateItem.blackGlass());
        Rarity rarity = plugin.getRarityManager().getRarity(drop.getRarityId());
        double baseChance = plugin.getLootPoolManager().getBaseChance(drop) * 100.0;

        // Slot 13: Item preview / replace
        ItemStack display = drop.getItem();
        display.setAmount(1);
        setItem(13, display, e -> {
            ItemStack cursor = e.getCursor();
            ItemStack replacement = (cursor != null && !cursor.getType().isAir())
                    ? cursor.clone()
                    : player.getInventory().getItemInMainHand().clone();
            if (replacement.getType().isAir()) {
                Messages.send(player, "<yellow>Hold an item on your cursor or main hand to replace this drop's item.");
                return;
            }
            replacement.setAmount(1);
            drop.setItem(replacement);
            plugin.getLootPoolManager().updateDrop(drop);
            Messages.send(player, "<green>Updated drop item for <white>" + drop.getId() + "<green>.");
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.4f);
            refresh(player);
        });

        // Slot 20: Weight / Chance
        setItem(20, CreateItem.createItem(
                Material.GOLD_NUGGET,
                "<yellow><bold>Weight / Chance",
                List.of(
                        "<gray>Current Weight: <white>" + Messages.numberFormat(drop.getWeight()),
                        "<gray>Base Chance: <green>" + String.format("%.2f%%", baseChance),
                        "",
                        "<yellow>Left-Click <gray>to type exact weight",
                        "<green>Right-Click <gray>+5 weight",
                        "<red>Shift-Right-Click <gray>-5 weight"
                )
        ), e -> {
            if (e.isShiftClick() && e.isRightClick()) {
                drop.setWeight(Math.max(0.0, drop.getWeight() - 5.0));
                plugin.getLootPoolManager().updateDrop(drop);
                refresh(player);
            } else if (e.isRightClick()) {
                drop.setWeight(drop.getWeight() + 5.0);
                plugin.getLootPoolManager().updateDrop(drop);
                refresh(player);
            } else {
                AgentLib.INSTANCE.getChatPromptManager().promptDouble(
                        player,
                        "<yellow>Enter new weight for <white>" + drop.getId() + "<yellow>:",
                        val -> {
                            drop.setWeight(Math.max(0.0, val));
                            plugin.getLootPoolManager().updateDrop(drop);
                            Messages.send(player, "<green>Set weight to <white>" + Messages.numberFormat(drop.getWeight()));
                            open(player);
                        },
                        () -> open(player)
                );
            }
        });

        // Slot 21: Sell Value
        setItem(21, CreateItem.createItem(
                Material.EMERALD,
                "<gold><bold>Sell Value",
                List.of(
                        "<gray>Current Value: <gold>" + plugin.getEconomyManager().format(drop.getSellValue()),
                        "",
                        "<yellow>Left-Click <gray>to type exact value",
                        "<green>Right-Click <gray>+50 value",
                        "<red>Shift-Right-Click <gray>-50 value"
                )
        ), e -> {
            if (e.isShiftClick() && e.isRightClick()) {
                drop.setSellValue(Math.max(0.0, drop.getSellValue() - 50.0));
                plugin.getLootPoolManager().updateDrop(drop);
                refresh(player);
            } else if (e.isRightClick()) {
                drop.setSellValue(drop.getSellValue() + 50.0);
                plugin.getLootPoolManager().updateDrop(drop);
                refresh(player);
            } else {
                AgentLib.INSTANCE.getChatPromptManager().promptDouble(
                        player,
                        "<yellow>Enter new sell value for <white>" + drop.getId() + "<yellow>:",
                        val -> {
                            drop.setSellValue(Math.max(0.0, val));
                            plugin.getLootPoolManager().updateDrop(drop);
                            Messages.send(player, "<green>Set sell value to <gold>" + plugin.getEconomyManager().format(drop.getSellValue()));
                            open(player);
                        },
                        () -> open(player)
                );
            }
        });

        // Slot 22: EXP Reward
        setItem(22, CreateItem.createItem(
                Material.EXPERIENCE_BOTTLE,
                "<light_purple><bold>EXP Reward",
                List.of(
                        "<gray>Current EXP: <light_purple>" + Messages.numberFormat(drop.getExpReward()),
                        "",
                        "<yellow>Left-Click <gray>to type exact EXP",
                        "<green>Right-Click <gray>+10 EXP",
                        "<red>Shift-Right-Click <gray>-10 EXP"
                )
        ), e -> {
            if (e.isShiftClick() && e.isRightClick()) {
                drop.setExpReward(Math.max(0.0, drop.getExpReward() - 10.0));
                plugin.getLootPoolManager().updateDrop(drop);
                refresh(player);
            } else if (e.isRightClick()) {
                drop.setExpReward(drop.getExpReward() + 10.0);
                plugin.getLootPoolManager().updateDrop(drop);
                refresh(player);
            } else {
                AgentLib.INSTANCE.getChatPromptManager().promptDouble(
                        player,
                        "<yellow>Enter new EXP reward for <white>" + drop.getId() + "<yellow>:",
                        val -> {
                            drop.setExpReward(Math.max(0.0, val));
                            plugin.getLootPoolManager().updateDrop(drop);
                            Messages.send(player, "<green>Set EXP reward to <light_purple>" + Messages.numberFormat(drop.getExpReward()));
                            open(player);
                        },
                        () -> open(player)
                );
            }
        });

        // Slot 23: Rarity
        List<String> rarityLore = new ArrayList<>();
        rarityLore.add("<gray>Current Rarity: " + rarity.getDisplayName());
        rarityLore.add("<gray>Order: <white>" + rarity.getOrder());
        rarityLore.add("<gray>Colors: <white>" + String.join(", ", rarity.getHexColors()));
        rarityLore.add("<gray>Particles on Catch: " + (plugin.getRarityManager().shouldSpawnParticles(rarity) ? "<green>YES" : "<red>NO"));
        rarityLore.add("");
        rarityLore.add("<yellow>Left-Click <gray>next rarity");
        rarityLore.add("<yellow>Right-Click <gray>previous rarity");
        setItem(23, CreateItem.createItem(Material.NETHER_STAR, "<aqua><bold>Rarity", rarityLore), e -> {
            Rarity next = e.isRightClick()
                    ? plugin.getRarityManager().getPreviousRarity(drop.getRarityId())
                    : plugin.getRarityManager().getNextRarity(drop.getRarityId());
            drop.setRarityId(next.getId());
            plugin.getLootPoolManager().updateDrop(drop);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
            refresh(player);
        });

        // Slot 24: Mutation
        String currentMutLabel;
        if (drop.getForcedMutationId() == null) {
            currentMutLabel = "<aqua>Random (Mutation Pool)";
        } else {
            Mutation mut = plugin.getMutationManager().getMutation(drop.getForcedMutationId());
            currentMutLabel = mut.getDisplayName() + " <dark_gray>(" + Messages.numberFormat(mut.getSellMultiplier()) + "x)";
        }
        setItem(24, CreateItem.createItem(
                Material.AMETHYST_SHARD,
                "<#AA00FF><bold>Mutation",
                List.of(
                        "<gray>Current: " + currentMutLabel,
                        "",
                        "<yellow>Left-Click <gray>to cycle mutation",
                        "<gray>Right-Click <gray>to reset to Random"
                )
        ), e -> {
            if (e.isRightClick()) {
                drop.setForcedMutationId(null);
            } else {
                drop.setForcedMutationId(plugin.getMutationManager().getNextMutationId(drop.getForcedMutationId()));
            }
            plugin.getLootPoolManager().updateDrop(drop);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.3f);
            refresh(player);
        });

        // Slot 29: Rename ID
        setItem(29, CreateItem.createItem(
                Material.NAME_TAG,
                "<white><bold>Drop ID: <aqua>" + drop.getId(),
                List.of("<gray>Click to rename this drop's unique ID.")
        ), e -> AgentLib.INSTANCE.getChatPromptManager().prompt(
                player,
                "<yellow>Enter new unique ID for <white>" + drop.getId() + "<yellow>:",
                input -> {
                    if (plugin.getLootPoolManager().renameDrop(drop, input)) {
                        Messages.send(player, "<green>Renamed drop ID to <white>" + drop.getId() + "<green>.");
                    } else {
                        Messages.send(player, "<red>Could not rename drop (ID already exists or invalid).");
                    }
                    new DropAttributeEditorGui(plugin, drop).open(player);
                },
                () -> open(player)
        ));

        // Slot 31: Preview Particle
        setItem(31, CreateItem.createItem(
                Material.FIREWORK_ROCKET,
                "<light_purple><bold>Preview Rarity Particle",
                List.of("<gray>Shoots up the multi-color particle", "<gray>matching all colors of " + rarity.getDisplayName() + "<gray>.")
        ), e -> {
            ParticleAnimations.shootUpMultiColor(plugin, player.getLocation().add(0, 0.4, 0), rarity.getColors(), 3.2, 0.5, 22, 1.3f);
            Messages.send(player, "<gray>Previewed particles for " + rarity.getDisplayName() + "<gray>.");
        });

        // Slot 33: Delete
        setItem(33, CreateItem.createItem(
                Material.TNT,
                "<red><bold>Delete Drop",
                List.of("<gray>Permanently remove this drop", "<gray>from the fishing loot pool.")
        ), e -> {
            plugin.getLootPoolManager().removeDrop(drop.getId());
            Messages.send(player, "<red>Deleted drop <white>" + drop.getId() + "<red>.");
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.7f, 1.0f);
            new LootPoolEditorGui(plugin).open(player);
        });

        // Slot 40: Back
        setItem(40, CreateItem.createItem(Material.BARRIER, "<red>Back to Loot Editor"), e -> new LootPoolEditorGui(plugin).open(player));
    }
}
