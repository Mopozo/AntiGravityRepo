package mopo.mopoDungeons.generation;

import mopo.mopoDungeons.model.LootEntry;
import mopo.mopoDungeons.model.LootPool;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.Lootable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Populates containers in vanilla LootTable style: random rolls, optional stack splitting,
 * and scattered non-sequential slot placement.
 */
public final class VanillaLootPlacer {

    private VanillaLootPlacer() {}

    public static boolean populateContainer(Block block, LootPool pool, Random random) {
        if (block == null || pool == null || pool.getEntries().isEmpty()) return false;
        BlockState state = block.getState();
        if (state instanceof Lootable lootable && lootable.hasLootTable()) {
            lootable.clearLootTable();
            state.update(false, false);
            state = block.getState();
        }
        if (!(state instanceof Container container)) {
            return false;
        }
        Inventory inv = container.getInventory();
        inv.clear();

        List<ItemStack> rolled = rollItems(pool, random);
        if (rolled.isEmpty()) return true;

        Map<Integer, ItemStack> placement = planScatteredSlots(
                rolled, inv.getSize(), pool.isVanillaScatter(), pool.isSplitStacks(), random
        );
        for (Map.Entry<Integer, ItemStack> entry : placement.entrySet()) {
            inv.setItem(entry.getKey(), entry.getValue());
        }
        return true;
    }

    public static List<ItemStack> rollItems(LootPool pool, Random random) {
        List<ItemStack> rolled = new ArrayList<>();
        List<LootEntry> entries = pool.getEntries();
        if (entries.isEmpty()) return rolled;

        double totalWeight = pool.getTotalWeight();
        if (totalWeight <= 0.0) return rolled;

        int minR = pool.getMinRolls();
        int maxR = pool.getMaxRolls();
        int rolls = minR + (maxR > minR ? random.nextInt(maxR - minR + 1) : 0);

        for (int i = 0; i < rolls; i++) {
            LootEntry chosen = pickWeighted(entries, totalWeight, random);
            if (chosen == null) continue;
            if (chosen.getChance() < 1.0 && random.nextDouble() > chosen.getChance()) {
                continue;
            }
            int minA = chosen.getMinAmount();
            int maxA = chosen.getMaxAmount();
            int amount = minA + (maxA > minA ? random.nextInt(maxA - minA + 1) : 0);
            ItemStack stack = chosen.getItem();
            stack.setAmount(Math.max(1, Math.min(stack.getMaxStackSize(), amount)));
            rolled.add(stack);
        }
        return rolled;
    }

    /**
     * Pure testable slot-placement helper mimicking vanilla LootTable.shuffleAndSplitItems.
     * Maps slot index -> [itemIndex, amount].
     */
    public static Map<Integer, int[]> planScatteredSlotIndices(
            List<Integer> amounts,
            int invSize,
            boolean vanillaScatter,
            boolean splitStacks,
            Random random
    ) {
        Map<Integer, int[]> result = new LinkedHashMap<>();
        if (amounts.isEmpty() || invSize <= 0) return result;

        List<int[]> working = new ArrayList<>(amounts.size());
        for (int i = 0; i < amounts.size(); i++) {
            int amt = amounts.get(i);
            if (amt > 0) {
                working.add(new int[]{i, amt});
            }
        }
        if (working.isEmpty()) return result;

        if (!vanillaScatter) {
            int slot = 0;
            for (int[] entry : working) {
                if (slot >= invSize) break;
                result.put(slot++, entry);
            }
            return result;
        }

        // Split stacks organically (like vanilla LootTable.shuffleAndSplitItems)
        if (splitStacks) {
            List<Integer> splittableIndices = new ArrayList<>();
            int maxSplits = Math.max(2, invSize / 3);
            int splitsDone = 0;
            while (working.size() < invSize && splitsDone < maxSplits) {
                splittableIndices.clear();
                for (int i = 0; i < working.size(); i++) {
                    if (working.get(i)[1] > 1) {
                        splittableIndices.add(i);
                    }
                }
                if (splittableIndices.isEmpty()) break;
                int idx = splittableIndices.get(random.nextInt(splittableIndices.size()));
                int[] stack = working.remove(idx);
                int amount = stack[1];
                int take = 1 + random.nextInt(amount - 1);
                working.add(new int[]{stack[0], take});
                working.add(new int[]{stack[0], amount - take});
                splitsDone++;
            }
        }

        List<Integer> slots = new ArrayList<>(invSize);
        for (int i = 0; i < invSize; i++) slots.add(i);
        Collections.shuffle(slots, random);

        int slotCursor = 0;
        for (int[] entry : working) {
            if (slotCursor >= slots.size()) break;
            result.put(slots.get(slotCursor++), entry);
        }
        return result;
    }

    public static Map<Integer, ItemStack> planScatteredSlots(
            List<ItemStack> items,
            int invSize,
            boolean vanillaScatter,
            boolean splitStacks,
            Random random
    ) {
        Map<Integer, ItemStack> result = new LinkedHashMap<>();
        if (items.isEmpty() || invSize <= 0) return result;
        List<ItemStack> valid = new ArrayList<>(items.size());
        List<Integer> amounts = new ArrayList<>(items.size());
        for (ItemStack item : items) {
            if (item != null && !item.getType().isAir() && item.getAmount() > 0) {
                valid.add(item);
                amounts.add(item.getAmount());
            }
        }
        Map<Integer, int[]> planned = planScatteredSlotIndices(amounts, invSize, vanillaScatter, splitStacks, random);
        for (Map.Entry<Integer, int[]> e : planned.entrySet()) {
            ItemStack clone = valid.get(e.getValue()[0]).clone();
            clone.setAmount(e.getValue()[1]);
            result.put(e.getKey(), clone);
        }
        return result;
    }

    private static LootEntry pickWeighted(List<LootEntry> entries, double totalWeight, Random random) {
        double roll = random.nextDouble() * totalWeight;
        double acc = 0.0;
        for (LootEntry entry : entries) {
            acc += entry.getWeight();
            if (roll <= acc) return entry;
        }
        return entries.getLast();
    }
}
