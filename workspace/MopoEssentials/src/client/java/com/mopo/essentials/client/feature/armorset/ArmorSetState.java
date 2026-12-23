package com.mopo.essentials.client.feature.armorset;

import com.mopo.fabriclib.client.gui.widget.ArmorPreviewWidget;
import com.mopo.fabriclib.client.gui.widget.HeadGridWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.head.HeadDatabaseService;
import com.mopo.fabriclib.client.preset.ArmorSetStorage;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Shared state, enums, widget references, and pure slot/target helpers for the Armor Set feature package.
 */
final class ArmorSetState {
	enum SubMode {
		STYLE("Set & Style"),
		HEADS("Head Search"),
		SETS("Saved Sets");

		final String label;

		SubMode(String label) {
			this.label = label;
		}
	}

	enum ArmorTier {
		LEATHER("Leather", Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
		COPPER("Copper", Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS),
		CHAIN("Chain", Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS),
		IRON("Iron", Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS),
		GOLD("Gold", Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS),
		DIAMOND("Diamond", Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
		NETHERITE("Netherite", Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS);

		final String label;
		final Item head, chest, legs, feet;

		ArmorTier(String label, Item head, Item chest, Item legs, Item feet) {
			this.label = label;
			this.head = head;
			this.chest = chest;
			this.legs = legs;
			this.feet = feet;
		}

		Item forSlot(EquipmentSlot slot) {
			return switch (slot) {
				case HEAD -> head;
				case CHEST -> chest;
				case LEGS -> legs;
				case FEET -> feet;
				default -> head;
			};
		}
	}

	SubMode subMode = SubMode.STYLE;
	EquipmentSlot selectedSlot = EquipmentSlot.HEAD;
	final Set<EquipmentSlot> selectedTargets = EnumSet.of(
			EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	);
	boolean autoSpin = false;

	String dyeHex = "#5B8CFF";
	int dyeRgb = 0x5B8CFF;
	boolean dyeColorPickerOpen = false;
	boolean dyeGradientOpen = false;
	final GradientEngine.GradientOptions armorGradOpts = new GradientEngine.GradientOptions();
	int armorGradStopIdx = 0;
	int armorGradPresetIdx = 0;
	int armorGradBarY = -1;
	long cachedArmorGradSig = Long.MIN_VALUE;
	final int[] cachedArmorGradBarArgb = new int[48];
	final Random random = new Random();
	int trimMatIdx = 0;
	int trimPatIdx = 0;
	String handItemDraft = "minecraft:diamond_sword";

	// Head Searcher state
	int headSourceIndex = 0;
	String headQuery = "";
	String manualHeadInput = "";
	boolean headSearching = false;
	boolean headCatalogRequested = false;
	List<HeadDatabaseService.HeadEntry> headResults = new ArrayList<>();
	HeadDatabaseService.HeadEntry selectedHead = null;
	ItemStack selectedHeadPreview = ItemStack.EMPTY;

	// Saved Sets state
	String draftSetName = "My Armor Set";
	ArmorSetStorage.SavedArmorSet selectedSet = null;

	ArmorPreviewWidget previewWidget;
	StudioTextBox dyeBox;
	StudioColorPicker dyeColorPicker;
	StudioColorPicker armorGradPicker;
	StudioButton dyeWheelBtn;
	StudioButton dyeGradBtn;
	final List<StudioButton> armorGradStopBtns = new ArrayList<>();
	StudioTextBox handItemBox;
	StudioTextBox headSearchBox;
	StudioTextBox manualTexBox;
	HeadGridWidget headGrid;
	StudioTextBox setNameBox;
	StudioListWidget<ArmorSetStorage.SavedArmorSet> setList;

	static boolean isHandSlot(EquipmentSlot slot) {
		return slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
	}

	boolean isHandOnlyMode() {
		if (selectedTargets.isEmpty()) return false;
		for (EquipmentSlot s : selectedTargets) {
			if (!isHandSlot(s)) return false;
		}
		return true;
	}

	boolean isAllFourArmorSelected() {
		return selectedTargets.size() == ArmorPreviewWidget.ARMOR_SLOTS.length
				&& selectedTargets.contains(EquipmentSlot.HEAD)
				&& selectedTargets.contains(EquipmentSlot.CHEST)
				&& selectedTargets.contains(EquipmentSlot.LEGS)
				&& selectedTargets.contains(EquipmentSlot.FEET);
	}

	List<EquipmentSlot> getArmorTargets() {
		List<EquipmentSlot> list = new ArrayList<>();
		for (EquipmentSlot s : ArmorPreviewWidget.ARMOR_SLOTS) {
			if (selectedTargets.contains(s)) list.add(s);
		}
		return list;
	}

	List<EquipmentSlot> getHandTargets() {
		List<EquipmentSlot> list = new ArrayList<>();
		for (EquipmentSlot s : ArmorPreviewWidget.GEAR_SLOTS) {
			if (isHandSlot(s) && selectedTargets.contains(s)) list.add(s);
		}
		return list;
	}

	String formatTargetSummary() {
		if (selectedTargets.isEmpty()) return "None Selected";
		if (isAllFourArmorSelected()) return "All 4 Armor";
		List<String> names = new ArrayList<>();
		for (EquipmentSlot s : ArmorPreviewWidget.GEAR_SLOTS) {
			if (selectedTargets.contains(s)) {
				names.add(slotChipName(s));
			}
		}
		return String.join(" + ", names);
	}

	static String slotChipName(EquipmentSlot slot) {
		return switch (slot) {
			case MAINHAND -> "Main";
			case OFFHAND -> "Off";
			default -> slotDisplayName(slot);
		};
	}

	static String slotShortName(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> "H";
			case CHEST -> "C";
			case LEGS -> "L";
			case FEET -> "F";
			case MAINHAND -> "Mn";
			case OFFHAND -> "Of";
			default -> slot.getName();
		};
	}

	static String slotDisplayName(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> "Head";
			case CHEST -> "Chest";
			case LEGS -> "Legs";
			case FEET -> "Feet";
			case MAINHAND -> "Mainhand";
			case OFFHAND -> "Offhand";
			default -> slot.getName();
		};
	}

	static boolean isDyeableArmor(ItemStack stack) {
		return stack != null && !stack.isEmpty() && (
				stack.is(ItemTags.CAULDRON_CAN_REMOVE_DYE)
						|| stack.is(Items.LEATHER_HELMET)
						|| stack.is(Items.LEATHER_CHESTPLATE)
						|| stack.is(Items.LEATHER_LEGGINGS)
						|| stack.is(Items.LEATHER_BOOTS)
						|| stack.is(Items.WOLF_ARMOR)
						|| stack.is(Items.LEATHER_HORSE_ARMOR)
		);
	}
}
