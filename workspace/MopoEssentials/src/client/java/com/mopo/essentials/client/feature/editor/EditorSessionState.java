package com.mopo.essentials.client.feature.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Consumer;

/**
 * Holds working item state, undo/redo stacks, armor set mirror, tooltip cache, and status banner state.
 */
public final class EditorSessionState {
	public enum TargetSlot {
		MAINHAND("Main Hand", -1),
		OFFHAND("Offhand", Inventory.SLOT_OFFHAND),
		HEAD("Head", 39),
		CHEST("Chest", 38),
		LEGS("Legs", 37),
		FEET("Feet", 36);

		public final String label;
		public final int invSlot;

		TargetSlot(String label, int invSlot) {
			this.label = label;
			this.invSlot = invSlot;
		}
	}

	private TargetSlot targetSlot = TargetSlot.MAINHAND;
	private ItemStack originalStack = ItemStack.EMPTY;
	private ItemStack workingStack = ItemStack.EMPTY;
	private long workingStackRevision = 1L;
	private long cachedTooltipRevision = -1L;
	private List<Component> cachedTooltipLines = List.of();

	private final Deque<ItemStack> undoStack = new ArrayDeque<>();
	private final Deque<ItemStack> redoStack = new ArrayDeque<>();
	private final EnumMap<EquipmentSlot, ItemStack> armorSet = new EnumMap<>(EquipmentSlot.class);

	private String rgbDraftText = "";
	private int rgbLoreTarget = -1;

	private String statusMessage = "Ready.";
	private boolean statusError = false;
	private long statusTimestamp = 0L;

	public TargetSlot getTargetSlot() {
		return targetSlot;
	}

	public void setTargetSlot(TargetSlot slot) {
		this.targetSlot = slot;
	}

	public ItemStack getOriginalStack() {
		return originalStack;
	}

	public void setOriginalStack(ItemStack stack) {
		this.originalStack = stack;
	}

	public ItemStack getWorkingStack() {
		return workingStack;
	}

	public void setWorkingStackDirect(ItemStack stack) {
		this.workingStack = stack;
		this.workingStackRevision++;
	}

	public long getWorkingStackRevision() {
		return workingStackRevision;
	}

	public boolean canUndo() {
		return !undoStack.isEmpty();
	}

	public boolean canRedo() {
		return !redoStack.isEmpty();
	}

	public void clearHistory() {
		undoStack.clear();
		redoStack.clear();
	}

	public void loadSlotItem(TargetSlot slot, boolean clearHistory) {
		this.targetSlot = slot;
		Minecraft mc = Minecraft.getInstance();
		ItemStack found = ItemStack.EMPTY;
		if (mc.player != null) {
			int idx = slot.invSlot < 0 ? mc.player.getInventory().getSelectedSlot() : slot.invSlot;
			found = mc.player.getInventory().getItem(idx).copy();
		}
		if (found.isEmpty()) {
			found = new ItemStack(Items.DIAMOND_SWORD);
		}
		this.originalStack = found.copy();
		this.workingStack = found.copy();
		this.workingStackRevision++;
		if (clearHistory) {
			undoStack.clear();
			redoStack.clear();
		}
		this.rgbDraftText = workingStack.getHoverName().getString();
	}

	public void mutateStack(Consumer<ItemStack> mutator, boolean recordUndo) {
		if (recordUndo) {
			undoStack.push(workingStack.copy());
			if (undoStack.size() > 40) undoStack.removeLast();
			redoStack.clear();
		}
		mutator.accept(workingStack);
		workingStackRevision++;
		syncWorkingStackToArmorSet();
	}

	public void replaceStack(ItemStack newStack, boolean recordUndo) {
		if (recordUndo) {
			undoStack.push(workingStack.copy());
			if (undoStack.size() > 40) undoStack.removeLast();
			redoStack.clear();
		}
		workingStack = newStack.copy();
		workingStackRevision++;
		syncWorkingStackToArmorSet();
	}

	public boolean undo() {
		if (undoStack.isEmpty()) {
			return false;
		}
		redoStack.push(workingStack.copy());
		workingStack = undoStack.pop();
		workingStackRevision++;
		syncWorkingStackToArmorSet();
		return true;
	}

	public boolean redo() {
		if (redoStack.isEmpty()) {
			return false;
		}
		undoStack.push(workingStack.copy());
		workingStack = redoStack.pop();
		workingStackRevision++;
		syncWorkingStackToArmorSet();
		return true;
	}

	public void syncWorkingStackToArmorSet() {
		EquipmentSlot eq = toEquipmentSlot(targetSlot);
		if (eq != null) {
			armorSet.put(eq, workingStack.copy());
		}
	}

	public static EquipmentSlot toEquipmentSlot(TargetSlot slot) {
		return switch (slot) {
			case MAINHAND -> EquipmentSlot.MAINHAND;
			case OFFHAND -> EquipmentSlot.OFFHAND;
			case HEAD -> EquipmentSlot.HEAD;
			case CHEST -> EquipmentSlot.CHEST;
			case LEGS -> EquipmentSlot.LEGS;
			case FEET -> EquipmentSlot.FEET;
		};
	}

	public static TargetSlot toTargetSlot(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> TargetSlot.HEAD;
			case CHEST -> TargetSlot.CHEST;
			case LEGS -> TargetSlot.LEGS;
			case FEET -> TargetSlot.FEET;
			case OFFHAND -> TargetSlot.OFFHAND;
			default -> TargetSlot.MAINHAND;
		};
	}

	public ItemStack getArmorPiece(EquipmentSlot slot) {
		return armorSet.getOrDefault(slot, ItemStack.EMPTY);
	}

	public void putArmorPieceRaw(EquipmentSlot slot, ItemStack stack) {
		if (slot != null) {
			armorSet.put(slot, stack == null ? ItemStack.EMPTY : stack.copy());
		}
	}

	public void setArmorPiece(EquipmentSlot slot, ItemStack stack) {
		if (slot == null) return;
		ItemStack copy = stack == null ? ItemStack.EMPTY : stack.copy();
		armorSet.put(slot, copy);
		if (slot == toEquipmentSlot(targetSlot) && !copy.isEmpty()) {
			workingStack = copy.copy();
			workingStackRevision++;
			rgbDraftText = workingStack.getHoverName().getString();
		}
	}

	public void loadEquippedArmorSet() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			armorSet.put(EquipmentSlot.HEAD, ItemStack.EMPTY);
			armorSet.put(EquipmentSlot.CHEST, ItemStack.EMPTY);
			armorSet.put(EquipmentSlot.LEGS, ItemStack.EMPTY);
			armorSet.put(EquipmentSlot.FEET, ItemStack.EMPTY);
			armorSet.put(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			armorSet.put(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
			return;
		}
		Inventory inv = mc.player.getInventory();
		armorSet.put(EquipmentSlot.HEAD, inv.getItem(39).copy());
		armorSet.put(EquipmentSlot.CHEST, inv.getItem(38).copy());
		armorSet.put(EquipmentSlot.LEGS, inv.getItem(37).copy());
		armorSet.put(EquipmentSlot.FEET, inv.getItem(36).copy());
		armorSet.put(EquipmentSlot.MAINHAND, inv.getItem(inv.getSelectedSlot()).copy());
		armorSet.put(EquipmentSlot.OFFHAND, inv.getItem(Inventory.SLOT_OFFHAND).copy());
	}

	/**
	 * Returns cached vanilla tooltip lines, rebuilding only when {@link #workingStackRevision} changes.
	 */
	public List<Component> getCachedTooltipLines(Minecraft mc) {
		if (cachedTooltipRevision != workingStackRevision) {
			cachedTooltipRevision = workingStackRevision;
			cachedTooltipLines = workingStack.getTooltipLines(
					Item.TooltipContext.of(mc.level),
					mc.player,
					TooltipFlag.NORMAL
			);
		}
		return cachedTooltipLines;
	}

	public String getRgbDraftText() {
		return rgbDraftText;
	}

	public void setRgbDraftText(String text) {
		this.rgbDraftText = text == null ? "" : text;
	}

	public int getRgbLoreTarget() {
		return rgbLoreTarget;
	}

	public void setRgbLoreTarget(int loreIndex) {
		this.rgbLoreTarget = loreIndex;
	}

	public void showStatus(String message, boolean error) {
		this.statusMessage = message;
		this.statusError = error;
		this.statusTimestamp = System.currentTimeMillis();
	}

	public String getStatusMessage() {
		return statusMessage;
	}

	public boolean isStatusError() {
		return statusError;
	}

	public long getStatusTimestamp() {
		return statusTimestamp;
	}
}
