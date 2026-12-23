package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.MopoEssentials;
import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class AttributesTab extends AbstractEditorTab {
	private record AttrRow(Holder<Attribute> attribute, int modifierIndex) {
	}

	private record AttrRange(
			double min,
			double max,
			double step,
			double defaultAmount,
			EquipmentSlotGroup defaultSlot,
			AttributeModifier.Operation defaultOp,
			double[] quickValues
	) {
	}

	private static final DecimalFormat NUM_FMT = new DecimalFormat("0.###");
	private static final Set<String> FINE_SCALE_ATTRS = Set.of(
			"movement_speed", "flying_speed", "sneaking_speed", "gravity",
			"knockback_resistance", "explosion_knockback_resistance", "sweeping_damage_ratio",
			"movement_efficiency", "water_movement_efficiency", "submerged_mining_speed",
			"burning_time", "spawn_reinforcements_chance", "air_drag_modifier",
			"friction_modifier", "bounciness"
	);
	private static final Set<String> MEDIUM_SCALE_ATTRS = Set.of(
			"attack_speed", "scale", "step_height", "jump_strength",
			"block_break_speed", "fall_damage_multiplier", "attack_knockback",
			"entity_interaction_range", "block_interaction_range", "camera_distance"
	);
	private static final Set<String> ARMOR_SLOT_ATTRS = Set.of(
			"armor", "armor_toughness", "max_health", "max_absorption",
			"knockback_resistance", "explosion_knockback_resistance", "oxygen_bonus", "burning_time"
	);
	private static final Set<String> MAINHAND_SLOT_ATTRS = Set.of(
			"attack_damage", "attack_speed", "attack_knockback", "sweeping_damage_ratio",
			"block_break_speed", "mining_efficiency", "submerged_mining_speed",
			"entity_interaction_range", "block_interaction_range"
	);

	private String attrFilter = "";
	private boolean activeOnly = false;
	private Holder<Attribute> selectedAttr = Attributes.ATTACK_DAMAGE;
	private int selectedModIdx = -1;
	private double pendingAmount = 5.0;
	private EquipmentSlotGroup slotGroup = EquipmentSlotGroup.MAINHAND;
	private AttributeModifier.Operation operation = AttributeModifier.Operation.ADD_VALUE;
	private String pendingId = "";

	private StudioListWidget<AttrRow> attrList;
	private StudioSlider amountSlider;
	private StudioTextBox amountBox;
	private StudioTextBox idBox;
	private boolean loadingUi = false;
	private int statusLabelY = 0;

	public AttributesTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ensureSelectedValid();
		int curY = y;

		// Top bar: Search + Active Only toggle
		int toggleW = Math.min(94, Math.max(66, width / 3));
		int searchW = Math.max(60, width - toggleW - 4);
		StudioTextBox searchBox = adder.add(new StudioTextBox(font, x, curY, searchW, 19, "Search all attributes..."));
		searchBox.setValue(attrFilter);
		searchBox.setResponder(s -> {
			attrFilter = s;
			refreshAttrList();
		});
		adder.add(new StudioToggle(x + searchW + 4, curY, width - searchW - 4, 19, "Active Only", activeOnly, v -> {
			activeOnly = v;
			refreshAttrList();
		}));
		curY += 23;

		// Unified All-Attributes list (reused across rebuilds to preserve scroll position)
		int listH = Math.max(60, height - 158);
		if (attrList == null) {
			attrList = new StudioListWidget<>(x, curY, width, listH, 20, entry -> onSelectRow(entry.data()));
			attrList.setOnContextMenu((entry, idx, mx, my) -> {
				AttrRow row = entry.data();
				if (row.modifierIndex() >= 0) {
					removeModifierAt(row.modifierIndex());
				}
			});
		} else {
			attrList.setX(x);
			attrList.setY(curY);
			attrList.setSize(width, listH);
		}
		adder.add(attrList);
		refreshAttrList();
		curY += listH + 4;

		// Status label line drawn in renderOverlay
		statusLabelY = curY;
		curY += 12;

		// Row 1: Amount Slider + [-] [Amount] [+]
		AttrRange range = rangeFor(selectedAttr, operation);
		int rightW = 94;
		int sliderW = Math.max(60, width - rightW - 4);
		String sliderPrefix = operation == AttributeModifier.Operation.ADD_VALUE ? "Val" : "Mult";
		amountSlider = adder.add(new StudioSlider(
				x, curY, sliderW, 19, sliderPrefix,
				range.min(), range.max(),
				Math.clamp(pendingAmount, range.min(), range.max()),
				range.step(), false, v -> {
					pendingAmount = roundClean(v);
					if (amountBox != null && !amountBox.isFocused()) {
						setBoxQuiet(amountBox, formatNum(pendingAmount));
					}
					applyOrAddSelected(selectedModIdx < 0);
				}
		));

		int ctrlX = x + sliderW + 4;
		adder.add(new StudioButton(ctrlX, curY, 18, 19, "-", StudioButton.Variant.DEFAULT, b -> stepAmount(-1, range))
				.setTooltipText("Decrease value"));
		amountBox = adder.add(new StudioTextBox(font, ctrlX + 20, curY, 52, 19, "Amount"));
		setBoxQuiet(amountBox, formatNum(pendingAmount));
		amountBox.setResponder(s -> {
			if (loadingUi) return;
			try {
				double parsed = Double.parseDouble(s.trim());
				if (!Double.isFinite(parsed)) return;
				pendingAmount = parsed;
				if (amountSlider != null) {
					amountSlider.setValue(Math.clamp(parsed, range.min(), range.max()));
				}
				applyOrAddSelected(false);
			} catch (NumberFormatException ignored) {
			}
		});
		adder.add(new StudioButton(ctrlX + 74, curY, 18, 19, "+", StudioButton.Variant.DEFAULT, b -> stepAmount(1, range))
				.setTooltipText("Increase value"));
		curY += 22;

		// Row 2: Quick Value Chips
		int chipGap = 3;
		if (operation != AttributeModifier.Operation.ADD_VALUE) {
			double[] vals = range.quickValues();
			int cW = (width - chipGap * (vals.length - 1)) / vals.length;
			for (int i = 0; i < vals.length; i++) {
				double val = vals[i];
				int cx = x + i * (cW + chipGap);
				int cw = (i == vals.length - 1) ? (x + width - cx) : cW;
				String label = (val >= 0 ? "+" : "") + Math.round(val * 100.0) + "%";
				adder.add(new StudioButton(cx, curY, cw, 17, label, StudioButton.Variant.CHIP, b -> setQuickAmount(val, range))
						.setSelected(Math.abs(pendingAmount - val) < 1e-6));
			}
		} else {
			double[] vals = range.quickValues();
			int count = vals.length + 1; // +1 for sign flip
			int cW = (width - chipGap * (count - 1)) / count;
			for (int i = 0; i < vals.length; i++) {
				double val = vals[i];
				int cx = x + i * (cW + chipGap);
				String label = "+" + formatNum(val);
				adder.add(new StudioButton(cx, curY, cW, 17, label, StudioButton.Variant.CHIP, b -> setQuickAmount(val, range))
						.setSelected(Math.abs(pendingAmount - val) < 1e-6));
			}
			int flipX = x + vals.length * (cW + chipGap);
			adder.add(new StudioButton(flipX, curY, x + width - flipX, 17, "±", StudioButton.Variant.CHIP, b -> setQuickAmount(-pendingAmount, range))
					.setTooltipText("Flip Sign (+/-)"));
		}
		curY += 20;

		// Row 3: Operation Chips
		int opW = (width - 6) / 3;
		addOpChip(adder, x, curY, opW, "+Flat", AttributeModifier.Operation.ADD_VALUE, "Add flat value to base stat");
		addOpChip(adder, x + opW + 3, curY, opW, "+%Base", AttributeModifier.Operation.ADD_MULTIPLIED_BASE, "Add percentage of base stat");
		addOpChip(adder, x + (opW + 3) * 2, curY, x + width - (x + (opW + 3) * 2), "xTotal", AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, "Multiply total stat (0.5 = 1.5x)");
		curY += 20;

		// Row 4: Slot Selector Chips
		if (width >= 330) {
			EquipmentSlotGroup[] mainSlots = {
					EquipmentSlotGroup.ANY, EquipmentSlotGroup.MAINHAND, EquipmentSlotGroup.OFFHAND,
					EquipmentSlotGroup.ARMOR, EquipmentSlotGroup.HEAD, EquipmentSlotGroup.CHEST,
					EquipmentSlotGroup.LEGS, EquipmentSlotGroup.FEET
			};
			String[] labels = {"Any", "Main", "Off", "Armor", "Head", "Chest", "Legs", "Feet"};
			int sCount = mainSlots.length + 1;
			int sW = (width - 2 * (sCount - 1)) / sCount;
			for (int i = 0; i < mainSlots.length; i++) {
				EquipmentSlotGroup sg = mainSlots[i];
				int sx = x + i * (sW + 2);
				adder.add(new StudioButton(sx, curY, sW, 17, labels[i], StudioButton.Variant.CHIP, b -> selectSlot(sg))
						.setSelected(slotGroup == sg)
						.setTooltipText("Slot: " + sg.getSerializedName()));
			}
			boolean isExtra = slotGroup == EquipmentSlotGroup.HAND || slotGroup == EquipmentSlotGroup.BODY || slotGroup == EquipmentSlotGroup.SADDLE;
			String moreLabel = isExtra ? shortSlotName(slotGroup) : "More";
			int moreX = x + mainSlots.length * (sW + 2);
			adder.add(new StudioButton(moreX, curY, x + width - moreX, 17, moreLabel, StudioButton.Variant.CHIP, b -> {
				EquipmentSlotGroup next = switch (slotGroup) {
					case HAND -> EquipmentSlotGroup.BODY;
					case BODY -> EquipmentSlotGroup.SADDLE;
					default -> EquipmentSlotGroup.HAND;
				};
				selectSlot(next);
			}).setSelected(isExtra).setTooltipText("Cycle extra slots: hand / body / saddle"));
		} else {
			EquipmentSlotGroup[] mainSlots = {
					EquipmentSlotGroup.ANY, EquipmentSlotGroup.MAINHAND, EquipmentSlotGroup.OFFHAND,
					EquipmentSlotGroup.ARMOR, EquipmentSlotGroup.HEAD
			};
			String[] labels = {"Any", "Main", "Off", "Armor", "Head"};
			int sCount = mainSlots.length + 1;
			int sW = (width - 2 * (sCount - 1)) / sCount;
			for (int i = 0; i < mainSlots.length; i++) {
				EquipmentSlotGroup sg = mainSlots[i];
				int sx = x + i * (sW + 2);
				adder.add(new StudioButton(sx, curY, sW, 17, labels[i], StudioButton.Variant.CHIP, b -> selectSlot(sg))
						.setSelected(slotGroup == sg));
			}
			EquipmentSlotGroup[] overflow = {
					EquipmentSlotGroup.CHEST, EquipmentSlotGroup.LEGS, EquipmentSlotGroup.FEET,
					EquipmentSlotGroup.HAND, EquipmentSlotGroup.BODY, EquipmentSlotGroup.SADDLE
			};
			boolean isOverflow = false;
			int overflowIdx = -1;
			for (int i = 0; i < overflow.length; i++) {
				if (overflow[i] == slotGroup) {
					isOverflow = true;
					overflowIdx = i;
					break;
				}
			}
			final int nextOverflowIdx = (overflowIdx + 1) % overflow.length;
			int moreX = x + mainSlots.length * (sW + 2);
			String moreLabel = isOverflow ? "Slot: " + shortSlotName(slotGroup) : "More";
			adder.add(new StudioButton(moreX, curY, x + width - moreX, 17, moreLabel, StudioButton.Variant.CHIP, b -> selectSlot(overflow[nextOverflowIdx]))
					.setSelected(isOverflow));
		}
		curY += 20;

		// Row 5: Modifier ID + Action Buttons
		int idW = Math.max(72, (int) (width * 0.36));
		idBox = adder.add(new StudioTextBox(font, x, curY, idW, 18, "ID (auto)"));
		setBoxQuiet(idBox, pendingId);
		idBox.setResponder(s -> {
			if (loadingUi) return;
			pendingId = s.trim();
			if (selectedModIdx >= 0 && !pendingId.isEmpty() && Identifier.tryParse(pendingId) != null) {
				autoUpdateSelected(false);
			}
		});

		int btnStartX = x + idW + 4;
		int btnAreaW = x + width - btnStartX;
		int bW = (btnAreaW - 6) / 3;
		adder.add(new StudioButton(btnStartX, curY, bW, 18, "+ Add", StudioButton.Variant.PRIMARY, b -> addNewModifier())
				.setTooltipText("Add a new modifier for the selected attribute"));
		StudioButton removeBtn = adder.add(new StudioButton(btnStartX + bW + 3, curY, bW, 18, "Remove", StudioButton.Variant.DANGER, b -> removeModifierAt(selectedModIdx))
				.setTooltipText("Remove selected modifier"));
		removeBtn.active = selectedModIdx >= 0;
		adder.add(new StudioButton(btnStartX + (bW + 3) * 2, curY, x + width - (btnStartX + (bW + 3) * 2), 18, "Clear", StudioButton.Variant.DANGER, b -> {
			selectedModIdx = -1;
			pendingId = "";
			ctx.mutateStack(s -> s.remove(DataComponents.ATTRIBUTE_MODIFIERS), true);
			ctx.rebuildActiveTab();
		}).setTooltipText("Clear all attribute modifiers"));
	}

	private void addOpChip(WidgetAdder adder, int cx, int cy, int cw, String label, AttributeModifier.Operation op, String tooltip) {
		adder.add(new StudioButton(cx, cy, cw, 17, label, StudioButton.Variant.CHIP, b -> {
			operation = op;
			if (selectedModIdx >= 0) {
				autoUpdateSelected(true);
			}
			ctx.rebuildActiveTab();
		}).setSelected(operation == op).setTooltipText(tooltip));
	}

	private void selectSlot(EquipmentSlotGroup sg) {
		slotGroup = sg;
		if (selectedModIdx >= 0) {
			autoUpdateSelected(true);
		}
		ctx.rebuildActiveTab();
	}

	private void stepAmount(int dir, AttrRange range) {
		double step = (range.step() == 0.5 && Math.abs(pendingAmount) >= 5.0) ? 1.0 : range.step();
		setQuickAmount(roundClean(pendingAmount + dir * step), range);
	}

	private void setQuickAmount(double val, AttrRange range) {
		pendingAmount = roundClean(val);
		if (amountSlider != null) {
			amountSlider.setValue(Math.clamp(pendingAmount, range.min(), range.max()));
		}
		if (amountBox != null) {
			setBoxQuiet(amountBox, formatNum(pendingAmount));
		}
		applyOrAddSelected(true);
	}

	private void onSelectRow(AttrRow row) {
		List<ItemAttributeModifiers.Entry> entries = getModifiers().modifiers();
		if (row.modifierIndex() >= 0 && row.modifierIndex() < entries.size()) {
			var e = entries.get(row.modifierIndex());
			selectedModIdx = row.modifierIndex();
			selectedAttr = e.attribute();
			pendingAmount = e.modifier().amount();
			slotGroup = e.slot();
			operation = e.modifier().operation();
			pendingId = e.modifier().id().toString();
		} else {
			selectedModIdx = -1;
			selectedAttr = row.attribute();
			String path = attrPath(selectedAttr);
			slotGroup = defaultSlotFor(path);
			operation = defaultOpFor(path);
			pendingAmount = rangeFor(selectedAttr, operation).defaultAmount();
			pendingId = "";
		}
		ctx.rebuildActiveTab();
	}

	private void applyOrAddSelected(boolean recordUndo) {
		List<ItemAttributeModifiers.Entry> cur = getModifiers().modifiers();
		if (selectedModIdx >= 0 && selectedModIdx < cur.size()) {
			autoUpdateSelected(recordUndo);
		} else if (selectedAttr != null) {
			// Automatically add when the user moves the slider or picks a quick value on an unadded attribute
			addNewModifier();
		}
	}

	private void autoUpdateSelected(boolean recordUndo) {
		List<ItemAttributeModifiers.Entry> cur = getModifiers().modifiers();
		if (selectedModIdx < 0 || selectedModIdx >= cur.size() || selectedAttr == null) {
			return;
		}
		String rawId = idBox != null ? idBox.getValue().trim() : pendingId;
		Identifier modId = rawId.isEmpty() ? cur.get(selectedModIdx).modifier().id() : Identifier.tryParse(rawId);
		if (modId == null) return;
		ItemAttributeModifiers.Entry updated = new ItemAttributeModifiers.Entry(
				selectedAttr,
				new AttributeModifier(modId, pendingAmount, operation),
				slotGroup
		);
		ctx.mutateStack(s -> {
			List<ItemAttributeModifiers.Entry> list = new ArrayList<>(
					s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers()
			);
			if (selectedModIdx >= 0 && selectedModIdx < list.size()) {
				list.set(selectedModIdx, updated);
				s.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(list));
			}
		}, recordUndo);
		refreshAttrList();
	}

	private void addNewModifier() {
		if (selectedAttr == null) {
			ctx.showStatus("Select an attribute first.", true);
			return;
		}
		List<ItemAttributeModifiers.Entry> existing = getModifiers().modifiers();
		Set<Identifier> existingIds = new HashSet<>();
		for (var e : existing) {
			existingIds.add(e.modifier().id());
		}

		String rawId = idBox != null ? idBox.getValue().trim() : pendingId;
		Identifier parsed = rawId.isEmpty() ? null : Identifier.tryParse(rawId);
		if (!rawId.isEmpty() && parsed == null) {
			ctx.showStatus("Invalid modifier Identifier.", true);
			return;
		}
		Identifier modId = (parsed == null || existingIds.contains(parsed))
				? MopoEssentials.id("mod_" + UUID.randomUUID().toString().substring(0, 6))
				: parsed;

		pendingId = modId.toString();
		if (idBox != null) {
			setBoxQuiet(idBox, pendingId);
		}

		ItemAttributeModifiers.Entry newEntry = new ItemAttributeModifiers.Entry(
				selectedAttr,
				new AttributeModifier(modId, pendingAmount, operation),
				slotGroup
		);
		ctx.mutateStack(s -> {
			List<ItemAttributeModifiers.Entry> list = new ArrayList<>(
					s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers()
			);
			list.add(newEntry);
			selectedModIdx = list.size() - 1;
			s.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(list));
		}, true);
		refreshAttrList();
	}

	private void removeModifierAt(int idx) {
		List<ItemAttributeModifiers.Entry> list = new ArrayList<>(getModifiers().modifiers());
		if (idx < 0 || idx >= list.size()) return;
		list.remove(idx);
		if (selectedModIdx == idx) {
			selectedModIdx = Math.min(idx, list.size() - 1);
			if (selectedModIdx >= 0) {
				var e = list.get(selectedModIdx);
				selectedAttr = e.attribute();
				pendingAmount = e.modifier().amount();
				slotGroup = e.slot();
				operation = e.modifier().operation();
				pendingId = e.modifier().id().toString();
			} else {
				pendingId = "";
			}
		} else if (selectedModIdx > idx) {
			selectedModIdx--;
		}
		ctx.mutateStack(s -> {
			if (list.isEmpty()) s.remove(DataComponents.ATTRIBUTE_MODIFIERS);
			else s.set(DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(list));
		}, true);
		ctx.rebuildActiveTab();
	}

	private void refreshAttrList() {
		if (attrList == null) return;
		String q = attrFilter.trim().toLowerCase(Locale.ROOT);
		List<ItemAttributeModifiers.Entry> activeEntries = getModifiers().modifiers();
		Set<Holder<Attribute>> activeAttrs = new HashSet<>();

		List<StudioListWidget.Entry<AttrRow>> rows = new ArrayList<>();
		int selIdx = -1;

		for (int i = 0; i < activeEntries.size(); i++) {
			var e = activeEntries.get(i);
			activeAttrs.add(e.attribute());
			String display = attrDisplayName(e.attribute());
			String idStr = attrFullId(e.attribute());
			if (!matchesQuery(q, display, idStr)) continue;

			String amtStr = formatSignedAmount(e.modifier().amount(), e.modifier().operation());
			Component primary = Component.literal(display + " [" + amtStr + "]").withStyle(s -> s.withColor(0x7EF5A5));
			String secondary = e.slot().getSerializedName() + " | " + shortOpName(e.modifier().operation()) + " | " + e.modifier().id();
			rows.add(new StudioListWidget.Entry<>(new AttrRow(e.attribute(), i), primary, secondary, 0x5EE88A, true));
			if (selectedModIdx == i) {
				selIdx = rows.size() - 1;
			}
		}

		if (!activeOnly) {
			List<Holder.Reference<Attribute>> all = BuiltInRegistries.ATTRIBUTE.listElements()
					.sorted(Comparator.comparing(ref -> ref.key().identifier().getPath()))
					.toList();
			for (Holder.Reference<Attribute> ref : all) {
				if (activeAttrs.contains(ref)) continue;
				String display = attrDisplayName(ref);
				String idStr = ref.key().identifier().toString();
				if (!matchesQuery(q, display, idStr)) continue;

				Component primary = Component.literal(display).withStyle(s -> s.withColor(0xE2E8F0));
				String secondary = idStr + "  (base: " + formatNum(ref.value().getDefaultValue()) + ")";
				rows.add(new StudioListWidget.Entry<>(new AttrRow(ref, -1), primary, secondary, -1, false));
				if (selectedModIdx < 0 && ref.equals(selectedAttr)) {
					selIdx = rows.size() - 1;
				}
			}
		}

		attrList.setEntries(rows);
		if (selIdx >= 0) {
			attrList.setSelectedIndex(selIdx);
		}
	}

	private void ensureSelectedValid() {
		List<ItemAttributeModifiers.Entry> entries = getModifiers().modifiers();
		if (selectedModIdx >= entries.size()) {
			selectedModIdx = -1;
			pendingId = "";
		}
		if (selectedAttr == null) {
			selectedAttr = Attributes.ATTACK_DAMAGE;
		}
	}

	private void setBoxQuiet(StudioTextBox box, String value) {
		loadingUi = true;
		try {
			box.setValue(value);
		} finally {
			loadingUi = false;
		}
	}

	private ItemAttributeModifiers getModifiers() {
		return ctx.getWorkingStack().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
	}

	private static boolean matchesQuery(String q, String display, String id) {
		if (q.isEmpty()) return true;
		return display.toLowerCase(Locale.ROOT).contains(q) || id.toLowerCase(Locale.ROOT).contains(q);
	}

	private static String attrFullId(Holder<Attribute> attr) {
		return attr.unwrapKey().map(k -> k.identifier().toString()).orElse("unknown");
	}

	private static String attrPath(Holder<Attribute> attr) {
		return attr.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
	}

	private static String attrDisplayName(Holder<Attribute> attr) {
		String descId = attr.value().getDescriptionId();
		String translated = Component.translatable(descId).getString();
		if (translated != null && !translated.isEmpty() && !translated.equals(descId)) {
			return translated;
		}
		String path = attrPath(attr);
		if (path.isEmpty()) return "Attribute";
		String[] parts = path.split("_");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (p.isEmpty()) continue;
			if (sb.length() > 0) sb.append(' ');
			sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
		}
		return sb.toString();
	}

	private static EquipmentSlotGroup defaultSlotFor(String path) {
		if (ARMOR_SLOT_ATTRS.contains(path)) return EquipmentSlotGroup.ARMOR;
		if (MAINHAND_SLOT_ATTRS.contains(path)) return EquipmentSlotGroup.MAINHAND;
		return EquipmentSlotGroup.ANY;
	}

	private static AttributeModifier.Operation defaultOpFor(String path) {
		return "movement_speed".equals(path)
				? AttributeModifier.Operation.ADD_MULTIPLIED_BASE
				: AttributeModifier.Operation.ADD_VALUE;
	}

	private static AttrRange rangeFor(Holder<Attribute> attr, AttributeModifier.Operation op) {
		String path = attrPath(attr);
		EquipmentSlotGroup defSlot = defaultSlotFor(path);
		AttributeModifier.Operation defOp = defaultOpFor(path);
		if (op != AttributeModifier.Operation.ADD_VALUE) {
			return new AttrRange(-1.0, 5.0, 0.05, 0.25, defSlot, defOp, new double[]{-0.5, 0.1, 0.25, 0.5, 1.0, 2.0});
		}
		if (FINE_SCALE_ATTRS.contains(path)) {
			return new AttrRange(-1.0, 2.0, 0.05, 0.1, defSlot, defOp, new double[]{0.05, 0.1, 0.25, 0.5, 1.0});
		}
		if (MEDIUM_SCALE_ATTRS.contains(path)) {
			double def = ("scale".equals(path) || "step_height".equals(path)) ? 0.5 : 1.0;
			return new AttrRange(-4.0, 10.0, 0.1, def, defSlot, defOp, new double[]{0.5, 1.0, 2.0, 4.0, 8.0});
		}
		double def = ("attack_damage".equals(path) || "max_health".equals(path)) ? 10.0 : 5.0;
		return new AttrRange(-20.0, 100.0, 0.5, def, defSlot, defOp, new double[]{1.0, 5.0, 10.0, 20.0, 50.0});
	}

	private static String shortOpName(AttributeModifier.Operation op) {
		return switch (op) {
			case ADD_VALUE -> "+Flat";
			case ADD_MULTIPLIED_BASE -> "+%Base";
			case ADD_MULTIPLIED_TOTAL -> "xTotal";
		};
	}

	private static String shortSlotName(EquipmentSlotGroup sg) {
		return switch (sg) {
			case ANY -> "Any";
			case MAINHAND -> "Main";
			case OFFHAND -> "Off";
			case HAND -> "Hand";
			case FEET -> "Feet";
			case LEGS -> "Legs";
			case CHEST -> "Chest";
			case HEAD -> "Head";
			case ARMOR -> "Armor";
			case BODY -> "Body";
			case SADDLE -> "Saddle";
		};
	}

	private static String formatSignedAmount(double amount, AttributeModifier.Operation op) {
		if (op == AttributeModifier.Operation.ADD_VALUE) {
			return (amount >= 0 ? "+" : "") + formatNum(amount);
		}
		if (op == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
			return (amount >= 0 ? "+" : "") + formatNum(amount * 100.0) + "%";
		}
		return "x" + formatNum(1.0 + amount);
	}

	private static String formatNum(double v) {
		double clean = Math.abs(v) < 1e-9 ? 0.0 : v;
		return NUM_FMT.format(clean);
	}

	private static double roundClean(double v) {
		return Math.round(v * 1000.0) / 1000.0;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		String name = selectedAttr != null ? attrDisplayName(selectedAttr) : "None";
		String label = selectedModIdx >= 0
				? "Selected: " + name + " (Modifier #" + (selectedModIdx + 1) + ")"
				: "Selected: " + name + " (Move slider or click + Add)";
		g.text(font, label, x, statusLabelY + 1, StudioThemeRenderer.textSecondary(), false);
	}
}
