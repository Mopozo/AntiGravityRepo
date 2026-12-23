package com.mopo.essentials.client.feature.armorset;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.widget.ArmorPreviewWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Manages the Set & Style sub-view: armor/hand materials, solid dye, trims, quick flags, and slot swapping.
 */
final class ArmorSetStyleView {
	private final EditorContext ctx;
	private final ArmorSetState st;
	private final ArmorSetGradientController gradientController;
	private final ArmorSetSavedSetsView savedSetsView;

	ArmorSetStyleView(EditorContext ctx, ArmorSetState st,
	                  ArmorSetGradientController gradientController,
	                  ArmorSetSavedSetsView savedSetsView) {
		this.ctx = ctx;
		this.st = st;
		this.gradientController = gradientController;
		this.savedSetsView = savedSetsView;
	}

	void buildStyleSubView(Font font, AbstractEditorTab.WidgetAdder adder, int rx, int ry, int rw, int y, int height) {
		int ry0 = ry;
		EquipmentSlot[] gearSlots = ArmorPreviewWidget.GEAR_SLOTS;
		int btnCount = gearSlots.length + 1;
		int tGap = 2;
		int tW = (rw - tGap * (btnCount - 1)) / btnCount;
		boolean compactLabels = rw < 235;
		for (int i = 0; i < gearSlots.length; i++) {
			EquipmentSlot slot = gearSlots[i];
			String label = compactLabels ? ArmorSetState.slotShortName(slot) : ArmorSetState.slotChipName(slot);
			StudioButton chip = new StudioButton(rx + i * (tW + tGap), ry0, tW, 18, label, StudioButton.Variant.CHIP, b -> {
				if (st.selectedTargets.contains(slot)) {
					st.selectedTargets.remove(slot);
				} else {
					st.selectedTargets.add(slot);
					st.selectedSlot = slot;
					if (ArmorSetState.isHandSlot(slot)) {
						ItemStack cur = ctx.getArmorPiece(slot);
						if (!cur.isEmpty()) st.handItemDraft = BuiltInRegistries.ITEM.getKey(cur.getItem()).toString();
					}
				}
				ctx.rebuildActiveTab();
			});
			chip.setSelected(st.selectedTargets.contains(slot));
			chip.setTooltipText("Toggle " + ArmorSetState.slotDisplayName(slot) + " in multi-select targets");
			adder.add(chip);
		}

		boolean all4 = st.isAllFourArmorSelected();
		int allX = rx + gearSlots.length * (tW + tGap);
		StudioButton allBtn = new StudioButton(allX, ry0, (rx + rw) - allX, 18, compactLabels ? "All4" : "All 4", StudioButton.Variant.CHIP, b -> {
			st.selectedTargets.clear();
			if (all4) {
				EquipmentSlot focus = ArmorSetState.isHandSlot(st.selectedSlot) ? EquipmentSlot.HEAD : st.selectedSlot;
				st.selectedSlot = focus;
				st.selectedTargets.add(focus);
			} else {
				for (EquipmentSlot s : ArmorPreviewWidget.ARMOR_SLOTS) st.selectedTargets.add(s);
			}
			ctx.rebuildActiveTab();
		});
		allBtn.setSelected(all4);
		allBtn.setTooltipText(all4 ? "Switch to single active armor piece" : "Select all 4 armor pieces");
		adder.add(allBtn);

		if (st.isHandOnlyMode()) {
			buildHandGearStyleSubView(font, adder, rx, ry0, rw);
			return;
		}

		int matY = ry0 + 31;
		int cols = 4;
		int gap = 3;
		int cw = (rw - gap * (cols - 1)) / cols;
		ArmorSetState.ArmorTier[] tiers = ArmorSetState.ArmorTier.values();
		for (int i = 0; i < tiers.length; i++) {
			ArmorSetState.ArmorTier tier = tiers[i];
			adder.add(new StudioButton(rx + (i % cols) * (cw + gap), matY + (i / cols) * 19, cw, 17, tier.label, StudioButton.Variant.CHIP, b ->
					applyMaterial(tier)));
		}
		int sIdx = tiers.length;
		boolean hasHead = st.selectedTargets.contains(EquipmentSlot.HEAD);
		boolean hasChest = st.selectedTargets.contains(EquipmentSlot.CHEST);
		String specLabel = (hasChest && !hasHead) ? "Elytra" : (hasHead && !hasChest ? "Turtle" : "Turtle/Ely");
		adder.add(new StudioButton(rx + (sIdx % cols) * (cw + gap), matY + (sIdx / cols) * 19, cw, 17, specLabel, StudioButton.Variant.CHIP, b -> {
			int changed = 0;
			if (st.selectedTargets.contains(EquipmentSlot.HEAD)) {
				swapPieceItem(EquipmentSlot.HEAD, Items.TURTLE_HELMET);
				changed++;
			}
			if (st.selectedTargets.contains(EquipmentSlot.CHEST)) {
				swapPieceItem(EquipmentSlot.CHEST, Items.ELYTRA);
				changed++;
			}
			ctx.showStatus(changed > 0 ? "Applied Turtle/Elytra to selected piece(s)." : "Select Head and/or Chest to equip Turtle Helmet / Elytra.", changed == 0);
		}).setTooltipText("Equip Turtle Helmet (if Head selected) and/or Elytra (if Chest selected)"));

		int dyeY = ry0 + 81;
		Integer parsedInit = GradientEngine.tryParseHex(st.dyeHex);
		if (parsedInit != null) st.dyeRgb = parsedInit;
		boolean tightDye = rw < 240;
		int wheelBtnW = tightDye ? 44 : 54;
		int gradBtnW = tightDye ? 40 : 48;
		int clrBtnW = tightDye ? 30 : 36;
		int boxW = Math.max(48, rw - wheelBtnW - gradBtnW - clrBtnW - 9);
		st.dyeBox = adder.add(new StudioTextBox(font, rx, dyeY, boxW, 18, "#RRGGBB"));
		st.dyeBox.setValue(st.dyeHex);
		st.dyeBox.setResponder(s -> {
			st.dyeHex = s;
			Integer parsed = GradientEngine.tryParseHex(s);
			if (parsed != null) {
				st.dyeRgb = parsed;
				if (st.dyeColorPicker != null) st.dyeColorPicker.setRgb(parsed, false);
				if (st.dyeWheelBtn != null) st.dyeWheelBtn.setBadgeColor(parsed);
				applyDyeLive(parsed);
			}
		});
		int bx1 = rx + boxW + 3;
		st.dyeWheelBtn = new StudioButton(bx1, dyeY, wheelBtnW, 18,
				st.dyeColorPickerOpen ? "Close" : "Wheel", StudioButton.Variant.CHIP, b -> {
			st.dyeColorPickerOpen = !st.dyeColorPickerOpen;
			if (st.dyeColorPickerOpen) st.dyeGradientOpen = false;
			ctx.rebuildActiveTab();
		});
		st.dyeWheelBtn.setBadgeColor(st.dyeRgb);
		st.dyeWheelBtn.setSelected(st.dyeColorPickerOpen);
		st.dyeWheelBtn.setTooltipText("Open Color Wheel, Chart, HSB & Eyedropper for Solid Dye");
		adder.add(st.dyeWheelBtn);

		int bx2 = bx1 + wheelBtnW + 3;
		st.dyeGradBtn = new StudioButton(bx2, dyeY, gradBtnW, 18,
				st.dyeGradientOpen ? "Close" : "Grad", StudioButton.Variant.CHIP, b -> {
			st.dyeGradientOpen = !st.dyeGradientOpen;
			if (st.dyeGradientOpen) {
				st.dyeColorPickerOpen = false;
				gradientController.applyArmorGradient(st.armorGradOpts, true);
			}
			ctx.rebuildActiveTab();
		});
		st.dyeGradBtn.setGradientBadgeColors(st.armorGradOpts.colors);
		st.dyeGradBtn.setSelected(st.dyeGradientOpen);
		st.dyeGradBtn.setTooltipText("Apply Multi-Stop Gradient across Selected Dyeable Armor Pieces");
		adder.add(st.dyeGradBtn);

		int bx3 = bx2 + gradBtnW + 3;
		adder.add(new StudioButton(bx3, dyeY, Math.max(clrBtnW, (rx + rw) - bx3), 18, "Clr", StudioButton.Variant.DANGER, b -> applyDye(null))
				.setTooltipText("Clear Dye Color on Selected Armor"));

		int swY = ry0 + 102;
		int[] swatches = {0xFF3B30, 0xFF9500, 0xFFD166, 0x34C759, 0x00C7BE, 0x5B8CFF, 0xAF52DE, 0x1E1E24};
		int swW = (rw - (swatches.length - 1) * 3) / swatches.length;
		for (int i = 0; i < swatches.length; i++) {
			int col = swatches[i];
			StudioButton sb = new StudioButton(rx + i * (swW + 3), swY, swW, 15, "", StudioButton.Variant.CHIP, b -> {
				st.dyeRgb = col;
				st.dyeHex = GradientEngine.formatHex(col);
				st.dyeBox.setValue(st.dyeHex);
				if (st.dyeColorPicker != null) st.dyeColorPicker.setRgb(col, false);
				applyDye(col);
			});
			sb.setBadgeColor(col);
			adder.add(sb);
		}

		st.armorGradBarY = -1;
		st.armorGradPicker = null;
		st.armorGradStopBtns.clear();

		if (st.dyeColorPickerOpen) {
			int pickerY = ry0 + 121;
			int pickerH = Math.max(72, (y + height - 24) - pickerY);
			st.dyeColorPicker = adder.add(new StudioColorPicker(rx, pickerY, rw, pickerH, st.dyeRgb, rgb -> {
				st.dyeRgb = rgb;
				st.dyeHex = GradientEngine.formatHex(rgb);
				if (st.dyeBox != null && !st.dyeBox.isFocused()) st.dyeBox.setValue(st.dyeHex);
				if (st.dyeWheelBtn != null) st.dyeWheelBtn.setBadgeColor(rgb);
				applyDyeLive(rgb);
			}).setItemStacksSupplier(gradientController::getEyedropperStacks)
					.setOnCommit(() -> applyDye(st.dyeRgb)));
			adder.add(new StudioButton(rx, pickerY + pickerH + 3, rw, 18, "Done", StudioButton.Variant.DEFAULT, b -> {
				st.dyeColorPickerOpen = false;
				ctx.rebuildActiveTab();
			}));
			return;
		}

		if (st.dyeGradientOpen) {
			gradientController.buildArmorGradientPanel(adder, rx, ry0 + 121, rw, y, height, this::applyDye);
			return;
		}

		int trimY = ry0 + 131;
		var matLookup = ctx.registries().lookupOrThrow(Registries.TRIM_MATERIAL);
		var patLookup = ctx.registries().lookupOrThrow(Registries.TRIM_PATTERN);
		List<Holder.Reference<TrimMaterial>> materials = matLookup.listElements()
				.sorted(Comparator.comparing(h -> h.key().identifier().toString())).toList();
		List<Holder.Reference<TrimPattern>> patterns = patLookup.listElements()
				.sorted(Comparator.comparing(h -> h.key().identifier().toString())).toList();
		if (!materials.isEmpty() && st.trimMatIdx >= materials.size()) st.trimMatIdx = 0;
		if (!patterns.isEmpty() && st.trimPatIdx >= patterns.size()) st.trimPatIdx = 0;

		int halfR = (rw - 4) / 2;
		String matName = materials.isEmpty() ? "none" : materials.get(st.trimMatIdx).key().identifier().getPath();
		String patName = patterns.isEmpty() ? "none" : patterns.get(st.trimPatIdx).key().identifier().getPath();
		adder.add(new StudioButton(rx, trimY, halfR, 18, "Mat: " + matName, StudioButton.Variant.DEFAULT, b -> {
			if (!materials.isEmpty()) {
				st.trimMatIdx = (st.trimMatIdx + 1) % materials.size();
				if (!patterns.isEmpty()) {
					ArmorTrim trim = new ArmorTrim(materials.get(st.trimMatIdx), patterns.get(st.trimPatIdx));
					int count = applyToArmorTargets(s -> s.set(DataComponents.TRIM, trim));
					if (count > 0) ctx.showStatus("Updated Armor Trim on " + count + " piece(s).", false);
				}
				ctx.rebuildActiveTab();
			}
		}));
		adder.add(new StudioButton(rx + halfR + 4, trimY, halfR, 18, "Pat: " + patName, StudioButton.Variant.DEFAULT, b -> {
			if (!patterns.isEmpty()) {
				st.trimPatIdx = (st.trimPatIdx + 1) % patterns.size();
				if (!materials.isEmpty()) {
					ArmorTrim trim = new ArmorTrim(materials.get(st.trimMatIdx), patterns.get(st.trimPatIdx));
					int count = applyToArmorTargets(s -> s.set(DataComponents.TRIM, trim));
					if (count > 0) ctx.showStatus("Updated Armor Trim on " + count + " piece(s).", false);
				}
				ctx.rebuildActiveTab();
			}
		}));

		adder.add(new StudioButton(rx, trimY + 21, rw, 17, "Clear Trim", StudioButton.Variant.DANGER, b -> {
			int count = applyToArmorTargets(s -> s.remove(DataComponents.TRIM));
			ctx.showStatus(count > 0 ? "Removed Armor Trim from " + count + " piece(s)." : "No matching armor pieces selected.", count == 0);
		}));

		int extY = ry0 + 183;
		adder.add(new StudioButton(rx, extY, halfR, 18, "Unbreakable", StudioButton.Variant.DEFAULT, b -> {
			int count = applyToTargets(s -> s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE));
			ctx.showStatus(count > 0 ? "Made " + count + " piece(s) unbreakable." : "No matching pieces selected.", count == 0);
		}));
		adder.add(new StudioButton(rx + halfR + 4, extY, halfR, 18, "Toggle Glint", StudioButton.Variant.DEFAULT, b -> {
			int count = applyToTargets(s -> {
				Boolean cur = s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
				if (Boolean.TRUE.equals(cur)) s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
				else s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
			});
			ctx.showStatus(count > 0 ? "Toggled glint override on " + count + " piece(s)." : "No matching pieces selected.", count == 0);
		}));
		adder.add(new StudioButton(rx, extY + 21, halfR, 18, "Prot IV", StudioButton.Variant.DEFAULT, b -> {
			var enchLookup = ctx.registries().lookupOrThrow(Registries.ENCHANTMENT);
			enchLookup.get(Enchantments.PROTECTION).ifPresent(prot -> {
				int count = applyToArmorTargets(s -> {
					ItemEnchantments.Mutable mut = new ItemEnchantments.Mutable(s.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
					mut.set(prot, 4);
					s.set(DataComponents.ENCHANTMENTS, mut.toImmutable());
				});
				ctx.showStatus(count > 0 ? "Added Protection IV to " + count + " armor piece(s)." : "No matching armor pieces selected.", count == 0);
			});
		}));
		adder.add(new StudioButton(rx + halfR + 4, extY + 21, halfR, 18, "Save to Vault", StudioButton.Variant.DEFAULT, b -> savedSetsView.saveSetToVault()));
	}

	private void buildHandGearStyleSubView(Font font, AbstractEditorTab.WidgetAdder adder, int rx, int ry0, int rw) {
		int tierY = ry0 + 31;
		String[] tierNames = {"Wood", "Stone", "Copper", "Iron", "Gold", "Diam.", "Neth."};
		String[] tierPrefixes = {"wooden_", "stone_", "copper_", "iron_", "golden_", "diamond_", "netherite_"};
		String targetLabel = st.formatTargetSummary();
		int tGap = 2;
		int tW = (rw - tGap * (tierNames.length - 1)) / tierNames.length;
		for (int i = 0; i < tierNames.length; i++) {
			String label = tierNames[i];
			String prefix = tierPrefixes[i];
			adder.add(new StudioButton(rx + i * (tW + tGap), tierY, tW, 17, label, StudioButton.Variant.CHIP, b -> applyHandTier(prefix))
					.setTooltipText("Switch " + targetLabel + " tool/weapon material to " + label));
		}

		int gearY = ry0 + 52;
		String[] presetIds = {
				"diamond_sword", "diamond_axe", "diamond_pickaxe", "diamond_shovel",
				"bow", "crossbow", "trident", "mace",
				"shield", "totem_of_undying", "spyglass", "lantern"
		};
		String[] presetLabels = {
				"Sword", "Axe", "Pickaxe", "Shovel",
				"Bow", "Crossbow", "Trident", "Mace",
				"Shield", "Totem", "Spyglass", "Lantern"
		};
		int cols = 4;
		int gap = 3;
		int cw = (rw - gap * (cols - 1)) / cols;
		for (int i = 0; i < presetIds.length; i++) {
			String idStr = presetIds[i];
			adder.add(new StudioButton(rx + (i % cols) * (cw + gap), gearY + (i / cols) * 19, cw, 17, presetLabels[i], StudioButton.Variant.CHIP, b ->
					BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(idStr)).ifPresent(item -> {
						int swapped = swapSelectedHandItems(item);
						st.handItemDraft = "minecraft:" + idStr;
						ctx.showStatus(swapped > 0 ? "Equipped " + idStr + " to " + st.formatTargetSummary() + "." : "Select Mainhand and/or Offhand above.", swapped == 0);
						ctx.rebuildActiveTab();
					})).setTooltipText("minecraft:" + idStr));
		}

		st.handItemBox = adder.add(new StudioTextBox(font, rx, ry0 + 123, rw, 18, "Item ID (e.g. minecraft:netherite_sword)"));
		EquipmentSlot previewHand = ArmorSetState.isHandSlot(st.selectedSlot) && st.selectedTargets.contains(st.selectedSlot)
				? st.selectedSlot
				: (st.getHandTargets().isEmpty() ? st.selectedSlot : st.getHandTargets().get(0));
		ItemStack curHand = ctx.getArmorPiece(previewHand);
		if (!curHand.isEmpty()) st.handItemDraft = BuiltInRegistries.ITEM.getKey(curHand.getItem()).toString();
		st.handItemBox.setValue(st.handItemDraft);
		st.handItemBox.setResponder(s -> {
			st.handItemDraft = s;
			Identifier id = Identifier.tryParse(s.trim());
			if (id != null) {
				BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> {
					if (item != Items.AIR) swapSelectedHandItems(item);
				});
			}
		});

		int optY = ry0 + 157;
		int halfR = (rw - 4) / 2;
		adder.add(new StudioButton(rx, optY, halfR, 18, "Unbreakable", StudioButton.Variant.DEFAULT, b -> {
			int count = applyToTargets(s -> s.set(DataComponents.UNBREAKABLE, Unit.INSTANCE));
			ctx.showStatus(count > 0 ? "Made " + count + " hand item(s) unbreakable." : "No hand item selected.", count == 0);
		}));
		adder.add(new StudioButton(rx + halfR + 4, optY, halfR, 18, "Toggle Glint", StudioButton.Variant.DEFAULT, b -> {
			int count = applyToTargets(s -> {
				Boolean cur = s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
				if (Boolean.TRUE.equals(cur)) s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
				else s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
			});
			ctx.showStatus(count > 0 ? "Toggled glint override on " + count + " item(s)." : "No hand item selected.", count == 0);
		}));
		adder.add(new StudioButton(rx, optY + 21, halfR, 18, "Sharpness V", StudioButton.Variant.DEFAULT, b -> {
			var enchLookup = ctx.registries().lookupOrThrow(Registries.ENCHANTMENT);
			enchLookup.get(Enchantments.SHARPNESS).ifPresent(sharp -> {
				int count = applyToTargets(s -> {
					ItemEnchantments.Mutable mut = new ItemEnchantments.Mutable(s.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY));
					mut.set(sharp, 5);
					s.set(DataComponents.ENCHANTMENTS, mut.toImmutable());
				});
				ctx.showStatus(count > 0 ? "Added Sharpness V to " + st.formatTargetSummary() + "." : "No hand item selected.", count == 0);
			});
		}));
		adder.add(new StudioButton(rx + halfR + 4, optY + 21, halfR, 18, "Save to Vault", StudioButton.Variant.DEFAULT, b -> savedSetsView.saveSetToVault()));
	}

	void toggleHelmetToPlayerHead() {
		ItemStack cur = ctx.getArmorPiece(EquipmentSlot.HEAD);
		if (cur.is(Items.PLAYER_HEAD)) {
			ItemStack next = new ItemStack(Items.NETHERITE_HELMET);
			if (!cur.isEmpty()) {
				next.applyComponents(cur.getComponentsPatch());
				next.remove(DataComponents.PROFILE);
			}
			ctx.setArmorPiece(EquipmentSlot.HEAD, next);
			ctx.showStatus("Switched Head slot to Helmet.", false);
		} else {
			ItemStack next = new ItemStack(Items.PLAYER_HEAD);
			if (!cur.isEmpty()) next.applyComponents(cur.getComponentsPatch());
			ctx.setArmorPiece(EquipmentSlot.HEAD, next);
			st.subMode = ArmorSetState.SubMode.HEADS;
			ctx.showStatus("Switched Head slot to Player Head — search heads on the right!", false);
		}
		st.selectedSlot = EquipmentSlot.HEAD;
		ctx.rebuildActiveTab();
	}

	private int swapSelectedHandItems(Item item) {
		int swapped = 0;
		for (EquipmentSlot handSlot : st.getHandTargets()) {
			swapPieceItem(handSlot, item);
			swapped++;
		}
		return swapped;
	}

	private void applyHandTier(String tierPrefix) {
		List<EquipmentSlot> hands = st.getHandTargets();
		if (hands.isEmpty()) {
			ctx.showStatus("Select Mainhand and/or Offhand above.", true);
			return;
		}
		String[] knownPrefixes = {"wooden_", "stone_", "copper_", "iron_", "golden_", "diamond_", "netherite_"};
		String lastId = null;
		int changed = 0;
		for (EquipmentSlot handSlot : hands) {
			ItemStack cur = ctx.getArmorPiece(handSlot);
			String suffix = "sword";
			if (!cur.isEmpty()) {
				String path = BuiltInRegistries.ITEM.getKey(cur.getItem()).getPath();
				for (String p : knownPrefixes) {
					if (path.startsWith(p)) {
						suffix = path.substring(p.length());
						break;
					}
				}
			}
			Item resolved = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(tierPrefix + suffix)).orElse(null);
			if (resolved == null) {
				resolved = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(tierPrefix + "sword")).orElse(null);
			}
			if (resolved != null && resolved != Items.AIR) {
				swapPieceItem(handSlot, resolved);
				lastId = BuiltInRegistries.ITEM.getKey(resolved).toString();
				changed++;
			}
		}
		if (changed > 0 && lastId != null) {
			st.handItemDraft = lastId;
			ctx.showStatus("Equipped " + lastId + " to " + st.formatTargetSummary() + ".", false);
			ctx.rebuildActiveTab();
		}
	}

	private void applyMaterial(ArmorSetState.ArmorTier tier) {
		List<EquipmentSlot> armorTargets = st.getArmorTargets();
		if (armorTargets.isEmpty()) {
			ctx.showStatus("Select at least 1 armor piece (Head, Chest, Legs, Feet) above.", true);
			return;
		}
		for (EquipmentSlot slot : armorTargets) swapPieceItem(slot, tier.forSlot(slot));
		ctx.showStatus("Applied " + tier.label + " material to " + armorTargets.size() + " piece(s).", false);
	}

	private void swapPieceItem(EquipmentSlot slot, Item item) {
		ItemStack old = ctx.getArmorPiece(slot);
		ItemStack next = new ItemStack(item);
		if (!old.isEmpty()) {
			next.applyComponents(old.getComponentsPatch());
			if (item != Items.PLAYER_HEAD) next.remove(DataComponents.PROFILE);
		}
		ctx.setArmorPiece(slot, next);
	}

	private void applyDyeLive(int rgb) {
		applyToArmorTargets(s -> {
			if (ArmorSetState.isDyeableArmor(s)) s.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
		});
	}

	private void applyDye(Integer rgb) {
		int dyed = 0;
		int skipped = 0;
		for (EquipmentSlot slot : st.getArmorTargets()) {
			ItemStack piece = ctx.getArmorPiece(slot);
			if (piece.isEmpty()) continue;
			if (rgb == null) {
				piece.remove(DataComponents.DYED_COLOR);
				ctx.setArmorPiece(slot, piece);
				dyed++;
			} else if (ArmorSetState.isDyeableArmor(piece)) {
				piece.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
				ctx.setArmorPiece(slot, piece);
				dyed++;
			} else {
				skipped++;
			}
		}
		if (dyed == 0) {
			ctx.showStatus(skipped > 0 ? "Selected armor is not dyeable (use Leather armor)." : "Select at least 1 equipped armor piece to dye.", true);
			return;
		}
		ctx.showStatus(rgb == null
				? "Cleared dye color on " + dyed + " piece(s)."
				: "Dyed " + dyed + " piece(s) " + GradientEngine.formatHex(rgb) + (skipped > 0 ? " (skipped " + skipped + " non-dyeable)." : "."), false);
	}

	private int applyToArmorTargets(Consumer<ItemStack> mutator) {
		return applyToSlotList(st.getArmorTargets(), mutator);
	}

	private int applyToTargets(Consumer<ItemStack> mutator) {
		List<EquipmentSlot> targets = new ArrayList<>();
		for (EquipmentSlot slot : ArmorPreviewWidget.GEAR_SLOTS) {
			if (st.selectedTargets.contains(slot)) targets.add(slot);
		}
		return applyToSlotList(targets, mutator);
	}

	private int applyToSlotList(List<EquipmentSlot> slots, Consumer<ItemStack> mutator) {
		int count = 0;
		for (EquipmentSlot slot : slots) {
			ItemStack piece = ctx.getArmorPiece(slot);
			if (!piece.isEmpty()) {
				mutator.accept(piece);
				ctx.setArmorPiece(slot, piece);
				count++;
			}
		}
		return count;
	}
}
