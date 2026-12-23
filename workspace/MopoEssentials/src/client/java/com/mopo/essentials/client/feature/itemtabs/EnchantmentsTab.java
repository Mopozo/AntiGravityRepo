package com.mopo.essentials.client.feature.itemtabs;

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
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class EnchantmentsTab extends AbstractEditorTab {
	private String searchQuery = "";
	private boolean compatibleOnly = false;
	private boolean storedMode = false;
	private int pendingLevel = 5;
	private Holder<Enchantment> selectedEnchantment;

	private StudioListWidget<Holder<Enchantment>> enchList;
	private StudioTextBox levelBox;
	private StudioSlider levelSlider;

	public EnchantmentsTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int curY = y;

		int targetW = Math.min(100, Math.max(66, width / 3));
		int compatW = Math.min(96, Math.max(60, width / 4));
		int filterW = Math.max(60, width - targetW - compatW - 8);
		StudioTextBox searchBox = adder.add(new StudioTextBox(font, x, curY, filterW, 20, "Search enchantments..."));
		searchBox.setValue(searchQuery);
		searchBox.setResponder(s -> {
			searchQuery = s;
			refreshList();
		});

		adder.add(new StudioToggle(x + filterW + 4, curY, compatW, 20, "Compat", compatibleOnly, v -> {
			compatibleOnly = v;
			refreshList();
		}));

		adder.add(new StudioButton(x + filterW + compatW + 8, curY, Math.max(targetW, (x + width) - (x + filterW + compatW + 8)), 20,
				storedMode ? "Target: Stored" : "Target: Active",
				StudioButton.Variant.CHIP, b -> {
			storedMode = !storedMode;
			ctx.rebuildActiveTab();
		}));
		curY += 24;

		int listH = Math.max(80, height - 92);
		enchList = adder.add(new StudioListWidget<>(x, curY, width, listH, 20, entry -> {
			selectedEnchantment = entry.data();
			int curLvl = getEnchantments().getLevel(selectedEnchantment);
			pendingLevel = curLvl > 0 ? curLvl : Math.max(1, selectedEnchantment.value().getMaxLevel());
			if (levelSlider != null) levelSlider.setValue(Math.min(255, pendingLevel));
			if (levelBox != null) levelBox.setValue(Integer.toString(pendingLevel));
		}));
		refreshList();
		curY += listH + 6;

		// Level controls (auto-save live onto selected enchantment)
		levelSlider = adder.add(new StudioSlider(x, curY, width - 58, 20, "Level", 1, 255, Math.min(255, pendingLevel), 1, true, v -> {
			pendingLevel = (int) Math.round(v);
			if (levelBox != null && !levelBox.isFocused()) {
				levelBox.setValue(Integer.toString(pendingLevel));
			}
			if (selectedEnchantment != null) {
				applyEnchantmentLive(selectedEnchantment, pendingLevel, false);
			}
		}));

		levelBox = adder.add(new StudioTextBox(font, x + width - 54, curY, 54, 20, "Lvl"));
		levelBox.setValue(Integer.toString(pendingLevel));
		levelBox.setResponder(s -> {
			try {
				int parsed = Math.clamp(Integer.parseInt(s.trim()), 0, 255);
				pendingLevel = parsed;
				if (levelSlider != null) levelSlider.setValue(Math.min(255, Math.max(1, parsed)));
				if (selectedEnchantment != null) {
					applyEnchantmentLive(selectedEnchantment, parsed, true);
				}
			} catch (NumberFormatException ignored) {
			}
		});
		curY += 24;

		int btnW = (width - 20) / 6;
		adder.add(new StudioButton(x, curY, btnW, 18, "Lv. 1", StudioButton.Variant.DEFAULT, b -> setSelectedLevel(1)));
		adder.add(new StudioButton(x + (btnW + 4), curY, btnW, 18, "Max Lv.", StudioButton.Variant.DEFAULT, b -> {
			if (selectedEnchantment != null) setSelectedLevel(selectedEnchantment.value().getMaxLevel());
		}).setTooltipText("Set to Vanilla Max Level"));
		adder.add(new StudioButton(x + (btnW + 4) * 2, curY, btnW, 18, "Lv. 10", StudioButton.Variant.DEFAULT, b -> setSelectedLevel(10)));
		adder.add(new StudioButton(x + (btnW + 4) * 3, curY, btnW, 18, "Lv. 255", StudioButton.Variant.DEFAULT, b -> setSelectedLevel(255)));
		adder.add(new StudioButton(x + (btnW + 4) * 4, curY, btnW, 18, "Remove", StudioButton.Variant.DANGER, b -> {
			if (selectedEnchantment != null) applyEnchantment(selectedEnchantment, 0);
		}));
		adder.add(new StudioButton(x + (btnW + 4) * 5, curY, btnW, 18, "Clear All", StudioButton.Variant.DANGER, b -> {
			ctx.mutateStack(s -> s.remove(storedMode ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS), true);
			refreshList();
			ctx.showStatus("Cleared all enchantments.", false);
		}));
	}

	private int parseLevel() {
		try {
			return Math.clamp(Integer.parseInt(levelBox.getValue().trim()), 0, 255);
		} catch (NumberFormatException e) {
			return pendingLevel;
		}
	}

	private void setSelectedLevel(int lvl) {
		pendingLevel = lvl;
		if (levelSlider != null) levelSlider.setValue(lvl);
		if (levelBox != null) levelBox.setValue(Integer.toString(lvl));
		if (selectedEnchantment != null) {
			applyEnchantment(selectedEnchantment, lvl);
		}
	}

	private void applyEnchantment(Holder<Enchantment> holder, int level) {
		applyEnchantmentLive(holder, level, true);
	}

	private void applyEnchantmentLive(Holder<Enchantment> holder, int level, boolean recordUndo) {
		ctx.mutateStack(s -> {
			var compType = storedMode ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
			ItemEnchantments cur = s.getOrDefault(compType, ItemEnchantments.EMPTY);
			ItemEnchantments.Mutable mut = new ItemEnchantments.Mutable(cur);
			if (level <= 0) {
				mut.removeIf(h -> h.equals(holder));
			} else {
				mut.set(holder, level);
			}
			ItemEnchantments updated = mut.toImmutable();
			if (updated.isEmpty()) s.remove(compType);
			else s.set(compType, updated);
		}, recordUndo);
		refreshList();
	}

	private ItemEnchantments getEnchantments() {
		var compType = storedMode ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
		return ctx.getWorkingStack().getOrDefault(compType, ItemEnchantments.EMPTY);
	}

	private void refreshList() {
		if (enchList == null) return;
		ItemStack stack = ctx.getWorkingStack();
		ItemEnchantments current = getEnchantments();
		String q = searchQuery.trim().toLowerCase(Locale.ROOT);

		var lookup = ctx.registries().lookupOrThrow(Registries.ENCHANTMENT);
		List<Holder.Reference<Enchantment>> all = lookup.listElements()
				.sorted(Comparator.comparingInt((Holder.Reference<Enchantment> h) -> current.getLevel(h) > 0 ? 0 : 1)
						.thenComparing(h -> h.key().identifier().toString()))
				.toList();

		List<StudioListWidget.Entry<Holder<Enchantment>>> rows = new ArrayList<>();
		int selIdx = -1;
		for (var ref : all) {
			if (compatibleOnly && !ref.value().canEnchant(stack)) {
				continue;
			}
			String idStr = ref.key().identifier().toString();
			String nameStr = ref.value().description().getString();
			if (!q.isEmpty() && !idStr.toLowerCase(Locale.ROOT).contains(q) && !nameStr.toLowerCase(Locale.ROOT).contains(q)) {
				continue;
			}
			int lvl = current.getLevel(ref);
			Component label = lvl > 0
					? Component.literal(nameStr + " [Lv. " + lvl + "]").withStyle(s -> s.withColor(0x7EF5A5))
					: Component.literal(nameStr);
			String sub = idStr + " (Vanilla Max: " + ref.value().getMaxLevel() + ")";
			rows.add(new StudioListWidget.Entry<>(ref, label, sub, lvl > 0 ? 0x5EE88A : -1, lvl > 0));
			if (selectedEnchantment != null && selectedEnchantment.equals(ref)) {
				selIdx = rows.size() - 1;
			}
		}
		enchList.setEntries(rows);
		if (selIdx >= 0) enchList.setSelectedIndex(selIdx);
		else if (!rows.isEmpty() && selectedEnchantment == null) {
			enchList.setSelectedIndex(0);
			selectedEnchantment = rows.get(0).data();
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (selectedEnchantment != null) {
			String name = selectedEnchantment.value().description().getString();
			g.text(font, "Selected: " + name, x, y + height - 2, StudioThemeRenderer.textMuted(), false);
		}
	}
}
