package com.mopo.displaystudio.gui.studio;

import com.mopo.displaystudio.gui.DisplayEditorOverlayScreen;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayProjectStorage;
import com.mopo.displaystudio.model.DisplaySnbtExporter;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public class BlueprintsStudioTab extends StudioTab {
	private final Runnable rebuild;
	private final BiConsumer<String, Boolean> status;
	private List<DisplayModel> blueprints = new ArrayList<>();
	private int selectedIdx = 0;

	public BlueprintsStudioTab(Runnable rebuild, BiConsumer<String, Boolean> status) {
		this.rebuild = rebuild;
		this.status = status;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		blueprints = DisplayProjectStorage.loadBlueprints();
		if (selectedIdx >= blueprints.size()) selectedIdx = Math.max(0, blueprints.size() - 1);

		Minecraft mc = Minecraft.getInstance();
		int listW = Math.min(230, Math.max(150, width / 2 - 8));
		int rightX = x + listW + 10;
		int rightW = width - listW - 10;

		StudioListWidget<DisplayModel> list = new StudioListWidget<>(x, y, listW, height - 26, 28, entry -> {
			if (entry != null && entry.data() != null) {
				selectedIdx = blueprints.indexOf(entry.data());
				rebuild.run();
			}
		});
		List<StudioListWidget.Entry<DisplayModel>> entries = new ArrayList<>();
		for (int i = 0; i < blueprints.size(); i++) {
			DisplayModel bp = blueprints.get(i);
			entries.add(new StudioListWidget.Entry<>(
					bp,
					Component.literal(bp.name),
					bp.parts.size() + " parts",
					0x4FC3F7,
					i == selectedIdx
			));
		}
		list.setEntries(entries);
		if (!blueprints.isEmpty()) list.setSelectedIndex(selectedIdx);
		adder.add(list);

		adder.add(new StudioButton(x, y + height - 22, listW, 18, "Import JSON from Clipboard", StudioButton.Variant.DEFAULT, b -> {
			String clip = mc != null ? mc.keyboardHandler.getClipboard() : "";
			try {
				DisplayModel imported = DisplaySnbtExporter.importBlueprintJson(clip);
				if (imported != null) {
					DisplayProjectStorage.saveBlueprint(imported);
					status.accept("Imported blueprint: " + imported.name, false);
					rebuild.run();
				} else {
					status.accept("Clipboard JSON is empty", true);
				}
			} catch (Exception e) {
				status.accept("Invalid blueprint JSON", true);
			}
		}));

		if (!blueprints.isEmpty() && rightW > 80) {
			DisplayModel sel = blueprints.get(selectedIdx);
			int bw = Math.min(185, rightW);
			int ay = y + 40;
			adder.add(new StudioButton(rightX, ay, bw, 20, "Spawn at Crosshair", StudioButton.Variant.PRIMARY, b -> {
				ClientDisplayWorldManager.get().spawnBlueprintAtLook(mc, sel, false);
				status.accept("Spawned " + sel.name, false);
				if (mc != null) mc.gui.setScreen(new DisplayEditorOverlayScreen());
			}));
			ay += 24;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Spawn at Player", StudioButton.Variant.DEFAULT, b -> {
				ClientDisplayWorldManager.get().spawnBlueprintAtLook(mc, sel, true);
				status.accept("Spawned " + sel.name + " at player", false);
				if (mc != null) mc.gui.setScreen(new DisplayEditorOverlayScreen());
			}));
			ay += 22;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Copy Blueprint JSON", StudioButton.Variant.DEFAULT, b -> {
				String json = DisplaySnbtExporter.exportBlueprintJson(sel);
				if (mc != null) mc.keyboardHandler.setClipboard(json);
				status.accept("Copied JSON (" + json.length() + " chars)", false);
			}));
			ay += 26;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Delete Blueprint", StudioButton.Variant.DANGER, b -> {
				if (DisplayProjectStorage.deleteBlueprint(sel)) {
					status.accept("Deleted blueprint: " + sel.name, false);
					rebuild.run();
				}
			}));
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int listW = Math.min(230, Math.max(150, width / 2 - 8));
		int rightX = x + listW + 10;
		if (blueprints.isEmpty()) {
			g.text(font, "No blueprints found.", rightX, y + 8, StudioThemeRenderer.textMuted());
			return;
		}
		DisplayModel sel = blueprints.get(selectedIdx);
		g.text(font, sel.name, rightX, y + 4, StudioThemeRenderer.textPrimary());
		g.text(font, "Parts: " + sel.parts.size(), rightX, y + 18, StudioThemeRenderer.textSecondary());
	}
}
