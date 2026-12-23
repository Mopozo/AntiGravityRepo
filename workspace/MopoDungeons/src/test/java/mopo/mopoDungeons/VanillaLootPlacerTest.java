package mopo.mopoDungeons;

import mopo.mopoDungeons.generation.VanillaLootPlacer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class VanillaLootPlacerTest {

    @Test
    void sequentialPlacementUsesFirstSlots() {
        List<Integer> amounts = List.of(4, 2);
        Map<Integer, int[]> placed = VanillaLootPlacer.planScatteredSlotIndices(amounts, 27, false, false, new Random(42));
        assertEquals(2, placed.size());
        assertTrue(placed.containsKey(0));
        assertTrue(placed.containsKey(1));
        assertEquals(4, placed.get(0)[1]);
        assertEquals(2, placed.get(1)[1]);
    }

    @Test
    void vanillaScatterSpreadsAndSplitsStacks() {
        List<Integer> amounts = List.of(12, 4, 8);
        Map<Integer, int[]> placed = VanillaLootPlacer.planScatteredSlotIndices(amounts, 27, true, true, new Random(12345));

        assertTrue(placed.size() > amounts.size(), "Expected stack splitting to spread items across more slots");
        int totalAmount = placed.values().stream().mapToInt(v -> v[1]).sum();
        assertEquals(24, totalAmount, "Total item amount must be conserved after splitting");
        assertTrue(placed.keySet().stream().allMatch(s -> s >= 0 && s < 27));
    }
}
