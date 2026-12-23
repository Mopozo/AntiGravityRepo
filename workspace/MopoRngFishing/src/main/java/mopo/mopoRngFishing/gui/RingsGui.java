package mopo.mopoRngFishing.gui;

import agent.agentLib.gui.AgentGui;
import agent.agentLib.inventories.Buffer;
import agent.agentLib.items.CreateItem;
import agent.agentLib.messages.Messages;
import mopo.mopoRngFishing.MopoRngFishing;
import mopo.mopoRngFishing.model.RingAttributes;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

public class RingsGui extends AgentGui {

    private final MopoRngFishing plugin;
    private final UUID targetUuid;
    private final String targetName;
    private final int maxSlots;
    private final int[] guiSlots;

    public RingsGui(MopoRngFishing plugin, UUID targetUuid, String targetName) {
        super(45, "<light_purple><bold>Rings: </bold></light_purple><white>" + targetName);
        this.plugin = plugin;
        this.targetUuid = targetUuid;
        this.targetName = targetName;
        this.maxSlots = plugin.getRingManager().getMaxSlots();
        this.guiSlots = computeSlots(maxSlots);

        onInteractiveSlotClick(event -> {
            if (!(event.getWhoClicked() instanceof Player clicker)) return;
            ItemStack cursor = event.getCursor();
            if (cursor != null && !cursor.getType().isAir() && !plugin.getRingManager().isRing(cursor)) {
                event.setCancelled(true);
                Messages.send(clicker, "<red>Only Fishing Rings can be equipped in ring slots!");
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                saveToBuffer();
                updateStatsIcon();
            });
        });

        onClose(event -> saveToBuffer());
    }

    private int[] computeSlots(int count) {
        int[] slots = new int[count];
        int start = 18;
        if (count <= 9) {
            int offset = (9 - count) / 2;
            for (int i = 0; i < count; i++) {
                slots[i] = start + offset + i;
            }
        } else {
            for (int i = 0; i < count; i++) {
                slots[i] = 9 + i;
            }
        }
        return slots;
    }

    @Override
    public void build(Player viewer) {
        fillBorder(CreateItem.blackGlass());
        Buffer buffer = plugin.getRingManager().getRingBuffer(targetUuid);
        Player targetOnline = Bukkit.getPlayer(targetUuid);
        int unlocked = targetOnline != null
                ? plugin.getRingManager().getUnlockedSlots(targetOnline)
                : plugin.getRingManager().getBaseSlots();

        for (int i = 0; i < maxSlots; i++) {
            int guiSlot = guiSlots[i];
            if (i < unlocked) {
                setInteractiveSlot(guiSlot);
                ItemStack ring = buffer.getItem(i);
                if (ring != null && !ring.getType().isAir()) {
                    setItem(guiSlot, ring.clone());
                }
            } else {
                int slotNumber = i + 1;
                setItem(guiSlot, CreateItem.createItem(
                        Material.RED_STAINED_GLASS_PANE,
                        "<red><bold>Locked Ring Slot #" + slotNumber,
                        List.of(
                                "<gray>Unlock with permission:",
                                "<yellow>moporngfishing.rings.slots." + slotNumber,
                                "<dark_gray>or <yellow>moporngfishing.rings.slot." + slotNumber
                        )
                ));
            }
        }

        updateStatsIcon();

        setItem(40, CreateItem.createItem(Material.BARRIER, "<red>Back to Hub"), e -> {
            saveToBuffer();
            new FishingHubGui(plugin).open(viewer);
        });
    }

    private void updateStatsIcon() {
        Buffer buffer = plugin.getRingManager().getRingBuffer(targetUuid);
        RingAttributes total = RingAttributes.empty();
        for (int i = 0; i < maxSlots; i++) {
            int guiSlot = guiSlots[i];
            ItemStack item = inventory.getItem(guiSlot);
            RingAttributes attrs = plugin.getRingManager().readRing(item);
            if (attrs != null) {
                total.add(attrs);
            }
        }
        setItem(4, CreateItem.createItem(
                Material.AMETHYST_CLUSTER,
                "<light_purple><bold>Active Ring Bonuses",
                List.of(
                        "<gray>Luck: <green>+" + Messages.numberFormat(total.getLuck()),
                        "<gray>Luck Multiplier: <green>+" + Messages.numberFormat(total.getLuckMultiplier()) + "x",
                        "<gray>Fishing Speed: <yellow>+" + Messages.numberFormat(total.getFishingSpeed()),
                        "<gray>Mutation Luck: <light_purple>+" + Messages.numberFormat(total.getMutationLuck()),
                        "<gray>EXP Multiplier: <aqua>+" + Messages.numberFormat(total.getExpMultiplier()) + "x",
                        "<gray>Sell Multiplier: <gold>+" + Messages.numberFormat(total.getSellMultiplier()) + "x"
                )
        ));
    }

    private void saveToBuffer() {
        Buffer buffer = plugin.getRingManager().getRingBuffer(targetUuid);
        Player targetOnline = Bukkit.getPlayer(targetUuid);
        int unlocked = targetOnline != null
                ? plugin.getRingManager().getUnlockedSlots(targetOnline)
                : maxSlots;
        for (int i = 0; i < maxSlots && i < unlocked; i++) {
            ItemStack item = inventory.getItem(guiSlots[i]);
            if (item != null && !item.getType().isAir() && plugin.getRingManager().isRing(item)) {
                buffer.setItem(item.clone(), i);
            } else {
                buffer.remove(i);
            }
        }
        plugin.getRingManager().saveRingBuffer(targetUuid);
    }
}
