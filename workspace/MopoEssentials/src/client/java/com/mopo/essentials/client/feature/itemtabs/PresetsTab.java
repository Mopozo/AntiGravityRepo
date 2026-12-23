package com.mopo.essentials.client.feature.itemtabs;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;

import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.preset.PresetManager;
import com.mopo.fabriclib.util.ItemSnbtHelper;
import com.mojang.serialization.DataResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PresetsTab extends AbstractEditorTab {
	private String filter = "";
	private PresetManager.ItemPreset selectedPreset;
	private StudioListWidget<PresetManager.ItemPreset> presetList;
	private StudioTextBox presetNameBox;

	public PresetsTab(EditorContext ctx) {
		super(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int curY = y;

		presetNameBox = adder.add(new StudioTextBox(font, x, curY + 11, width - 86, 20, "Preset name..."));
		presetNameBox.setValue(ctx.getWorkingStack().getHoverName().getString());
		adder.add(new StudioButton(x + width - 82, curY + 11, 82, 20, "Save Preset", StudioButton.Variant.PRIMARY, b -> {
			String name = presetNameBox.getValue().trim();
			if (name.isEmpty()) name = ctx.getWorkingStack().getHoverName().getString();
			boolean ok = PresetManager.savePreset(name, ctx.getWorkingStack(), ctx.registries());
			if (ok) {
				ctx.showStatus("Saved preset \"" + name + "\"", false);
				refreshList();
			} else {
				ctx.showStatus("Cannot save empty item.", true);
			}
		}));
		curY += 36;

		StudioTextBox searchBox = adder.add(new StudioTextBox(font, x, curY, width, 19, "Search saved presets..."));
		searchBox.setValue(filter);
		searchBox.setResponder(s -> {
			filter = s;
			refreshList();
		});
		curY += 23;

		int listH = Math.max(70, height - 88);
		presetList = adder.add(new StudioListWidget<>(x, curY, width, listH, 22, entry -> {
			selectedPreset = entry.data();
		}));
		refreshList();
		curY += listH + 6;

		int b4 = (width - 12) / 4;
		adder.add(new StudioButton(x, curY, b4, 20, "Load Preset", StudioButton.Variant.PRIMARY, b -> {
			if (selectedPreset == null) {
				ctx.showStatus("Select a preset first.", true);
				return;
			}
			var decoded = PresetManager.decodePreset(selectedPreset, ctx.registries());
			if (decoded.isPresent()) {
				ctx.replaceStack(decoded.get(), true);
				ctx.showStatus("Loaded preset \"" + selectedPreset.name + "\"", false);
			} else {
				ctx.showStatus("Failed to decode preset SNBT.", true);
			}
		}));
		adder.add(new StudioButton(x + b4 + 4, curY, b4, 20, "Paste SNBT", StudioButton.Variant.DEFAULT, b -> {
			String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
			DataResult<ItemStack> res = ItemSnbtHelper.decodeItemStack(clip, ctx.registries());
			if (res.result().isPresent()) {
				ctx.replaceStack(res.result().get(), true);
				ctx.showStatus("Loaded item from clipboard SNBT!", false);
			} else {
				ctx.showStatus("Clipboard is not valid ItemStack SNBT.", true);
			}
		}));
		adder.add(new StudioButton(x + (b4 + 4) * 2, curY, b4, 20, "Copy /give", StudioButton.Variant.DEFAULT, b -> {
			String cmd = ItemSnbtHelper.buildGiveCommand(ctx.getWorkingStack(), ctx.registries());
			Minecraft.getInstance().keyboardHandler.setClipboard(cmd);
			ctx.showStatus("Copied /give command!", false);
		}));
		adder.add(new StudioButton(x + (b4 + 4) * 3, curY, b4, 20, "Delete", StudioButton.Variant.DANGER, b -> {
			if (selectedPreset != null && PresetManager.deletePreset(selectedPreset.fileId)) {
				ctx.showStatus("Deleted preset \"" + selectedPreset.name + "\"", false);
				selectedPreset = null;
				refreshList();
			}
		}));
	}

	private void refreshList() {
		if (presetList == null) return;
		List<PresetManager.ItemPreset> all = PresetManager.listPresets();
		String q = filter.trim().toLowerCase(Locale.ROOT);
		List<StudioListWidget.Entry<PresetManager.ItemPreset>> rows = new ArrayList<>();
		for (var p : all) {
			if (!q.isEmpty() && !p.name.toLowerCase(Locale.ROOT).contains(q)) continue;
			rows.add(new StudioListWidget.Entry<>(p, Component.literal(p.name), p.itemSnbt, 0x5B8CFF, false));
		}
		presetList.setEntries(rows);
		if (!rows.isEmpty() && selectedPreset == null) {
			presetList.setSelectedIndex(0);
			selectedPreset = rows.get(0).data();
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		g.text(font, "Save Current Item to Local Presets", x, y + 1, StudioThemeRenderer.textSecondary(), false);
	}
}
