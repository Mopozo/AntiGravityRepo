package com.mopo.displaystudio.gui.studio;

import com.mopo.displaystudio.gui.DisplayEditorOverlayScreen;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayProjectStorage;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

public class ModelsStudioTab extends StudioTab {
	private final Runnable rebuild;
	private final BiConsumer<String, Boolean> status;
	private String filterQuery = "";
	private StudioListWidget<DisplayModel> listWidget;

	public ModelsStudioTab(Runnable rebuild, BiConsumer<String, Boolean> status) {
		this.rebuild = rebuild;
		this.status = status;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		Minecraft mc = Minecraft.getInstance();

		int listW = Math.min(230, Math.max(150, width / 2 - 8));
		int rightX = x + listW + 10;
		int rightW = width - listW - 10;

		StudioTextBox search = new StudioTextBox(font, x, y, listW, 18, "Filter models...");
		search.setValue(filterQuery);
		search.setResponder(q -> {
			filterQuery = q != null ? q.trim().toLowerCase(Locale.ROOT) : "";
			refreshEntries();
		});
		adder.add(search);

		listWidget = new StudioListWidget<>(x, y + 22, listW, height - 48, 28, entry -> {
			if (entry != null && entry.data() != null) {
				mgr.selectModel(entry.data());
				rebuild.run();
			}
		});
		refreshEntries();
		adder.add(listWidget);

		int hw = (listW - 4) / 2;
		adder.add(new StudioButton(x, y + height - 22, hw, 18, "+ New Model", StudioButton.Variant.PRIMARY, b -> {
			DisplayModel created = mgr.createModelAtLook(mc, null);
			status.accept("Created " + created.name, false);
			rebuild.run();
		}));
		adder.add(new StudioButton(x + hw + 4, y + height - 22, listW - hw - 4, 18,
				mgr.isAllModelsVisible() ? "Hide All" : "Show All", StudioButton.Variant.DEFAULT, b -> {
			mgr.setAllModelsVisible(!mgr.isAllModelsVisible());
			rebuild.run();
		}));

		// Right action panel
		DisplayModel sel = mgr.getSelectedModel();
		int ay = y + 54;
		if (sel != null && rightW > 80) {
			int bw = Math.min(180, rightW);
			adder.add(new StudioButton(rightX, ay, bw, 20, "Open in 3D Editor", StudioButton.Variant.PRIMARY, b -> {
				mgr.saveNow();
				if (mc != null) mc.gui.setScreen(new DisplayEditorOverlayScreen());
			}));
			ay += 24;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Copy /tp Command", StudioButton.Variant.DEFAULT, b -> {
				String tp = String.format(Locale.ROOT, "/tp @s %.2f %.2f %.2f", sel.x, sel.y, sel.z);
				if (mc != null) mc.keyboardHandler.setClipboard(tp);
				status.accept("Copied " + tp, false);
			}));
			ay += 22;
			adder.add(new StudioButton(rightX, ay, bw, 18, sel.visible ? "Hide Model" : "Show Model", StudioButton.Variant.DEFAULT, b -> {
				mgr.pushUndoSnapshot();
				sel.visible = !sel.visible;
				mgr.markDirty();
				mgr.syncModel(sel);
				rebuild.run();
			}));
			ay += 22;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Duplicate Model", StudioButton.Variant.DEFAULT, b -> {
				DisplayModel copy = mgr.duplicateSelectedModel();
				if (copy != null) {
					status.accept("Duplicated " + copy.name, false);
					rebuild.run();
				}
			}));
			ay += 22;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Save as Blueprint", StudioButton.Variant.DEFAULT, b -> {
				if (DisplayProjectStorage.saveBlueprint(sel)) {
					status.accept("Saved blueprint: " + sel.name, false);
				}
			}));
			ay += 26;
			adder.add(new StudioButton(rightX, ay, bw, 18, "Delete Model", StudioButton.Variant.DANGER, b -> {
				String n = sel.name;
				mgr.deleteModel(sel);
				status.accept("Deleted " + n, false);
				rebuild.run();
			}));
		}
	}

	private void refreshEntries() {
		if (listWidget == null) return;
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel sel = mgr.getSelectedModel();
		List<StudioListWidget.Entry<DisplayModel>> entries = new ArrayList<>();
		int selIdx = -1;
		for (DisplayModel m : mgr.getModels()) {
			if (!filterQuery.isEmpty() && !m.name.toLowerCase(Locale.ROOT).contains(filterQuery)) continue;
			boolean isSel = sel != null && sel.id.equals(m.id);
			if (isSel) selIdx = entries.size();
			String sub = m.parts.size() + " parts • " + String.format(Locale.ROOT, "%.1f, %.1f, %.1f", m.x, m.y, m.z);
			entries.add(new StudioListWidget.Entry<>(
					m,
					Component.literal((m.visible ? "" : "[H] ") + m.name),
					sub,
					m.visible ? 0x38D39F : 0x6B738A,
					isSel
			));
		}
		listWidget.setEntries(entries);
		if (selIdx >= 0) listWidget.setSelectedIndex(selIdx);
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int listW = Math.min(230, Math.max(150, width / 2 - 8));
		int rightX = x + listW + 10;
		DisplayModel sel = ClientDisplayWorldManager.get().getSelectedModel();
		if (sel == null) {
			g.text(font, "Select or create a model.", rightX, y + 8, StudioThemeRenderer.textMuted());
			return;
		}
		g.text(font, sel.name, rightX, y + 4, StudioThemeRenderer.textPrimary());
		g.text(font, "Parts: " + sel.parts.size() + (sel.showInAllWorlds ? "  •  All Worlds" : ""), rightX, y + 18, StudioThemeRenderer.textSecondary());
		g.text(font, String.format(Locale.ROOT, "Pos: %.2f, %.2f, %.2f", sel.x, sel.y, sel.z), rightX, y + 32, StudioThemeRenderer.textMuted());
	}
}
