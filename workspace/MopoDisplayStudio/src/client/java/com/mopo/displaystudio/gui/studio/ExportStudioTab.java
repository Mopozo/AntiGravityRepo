package com.mopo.displaystudio.gui.studio;

import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayPart;
import com.mopo.displaystudio.model.DisplayProjectStorage;
import com.mopo.displaystudio.model.DisplaySnbtExporter;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioToggle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.HolderLookup;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BiConsumer;

public class ExportStudioTab extends StudioTab {
	private enum ExportFormat {
		MODEL_SUMMON("Model /summon"),
		PART_SUMMON("Part /summon"),
		PART_SNBT("Part SNBT"),
		BLUEPRINT_JSON("Blueprint JSON");

		final String label;

		ExportFormat(String label) {
			this.label = label;
		}
	}

	private final Runnable rebuild;
	private final BiConsumer<String, Boolean> status;
	private ExportFormat format = ExportFormat.MODEL_SUMMON;
	private boolean relativeCoords = true;
	private String cachedOutput = "";
	private int previewScroll = 0;

	public ExportStudioTab(Runnable rebuild, BiConsumer<String, Boolean> status) {
		this.rebuild = rebuild;
		this.status = status;
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		Minecraft mc = Minecraft.getInstance();
		int cx = x;
		int cy = y;

		ExportFormat[] fmts = ExportFormat.values();
		int fw = (width - (fmts.length - 1) * 4) / fmts.length;
		for (int i = 0; i < fmts.length; i++) {
			ExportFormat f = fmts[i];
			StudioButton btn = new StudioButton(cx + i * (fw + 4), cy, fw, 18, f.label, StudioButton.Variant.CHIP, b -> {
				format = f;
				previewScroll = 0;
				rebuild.run();
			});
			btn.setSelected(format == f);
			adder.add(btn);
		}
		cy += 24;

		adder.add(new StudioToggle(cx, cy, 130, 16, "Relative (~ ~ ~)", relativeCoords, v -> {
			relativeCoords = v;
			rebuild.run();
		}));

		cachedOutput = generateOutput(mc);

		int by = y + height - 22;
		int bw = 115;
		adder.add(new StudioButton(cx, by, bw, 18, "Copy to Clipboard", StudioButton.Variant.PRIMARY, b -> {
			if (mc != null) mc.keyboardHandler.setClipboard(cachedOutput);
			status.accept("Copied " + cachedOutput.length() + " chars", false);
		}));
		adder.add(new StudioButton(cx + bw + 6, by, 145, 18, "Save to exports/ Folder", StudioButton.Variant.DEFAULT, b -> {
			DisplayModel m = ClientDisplayWorldManager.get().getSelectedModel();
			String name = m != null ? m.name : "export";
			String ext = format == ExportFormat.BLUEPRINT_JSON ? "json" : "mcfunction";
			try {
				Path out = DisplayProjectStorage.saveExportFile(name, ext, cachedOutput);
				status.accept("Saved " + out.getFileName(), false);
			} catch (Exception e) {
				status.accept("Failed to save export", true);
			}
		}));
		adder.add(new StudioButton(x + width - 52, by, 24, 18, "▲", StudioButton.Variant.GHOST, b -> previewScroll = Math.max(0, previewScroll - 4)));
		adder.add(new StudioButton(x + width - 24, by, 24, 18, "▼", StudioButton.Variant.GHOST, b -> previewScroll += 4));
	}

	private String generateOutput(Minecraft mc) {
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel m = mgr.getSelectedModel();
		if (m == null) return "// No model selected.";
		DisplayPart p = mgr.getSelectedPart();
		HolderLookup.Provider reg = mc != null && mc.level != null ? mc.level.registryAccess() : null;
		return switch (format) {
			case MODEL_SUMMON -> DisplaySnbtExporter.buildModelPassengerSummon(m, relativeCoords, reg);
			case PART_SUMMON -> p != null ? DisplaySnbtExporter.buildSinglePartSummon(m, p, relativeCoords, reg) : "// No part selected.";
			case PART_SNBT -> p != null ? DisplaySnbtExporter.buildPartSnbt(m, p, false, reg) : "{}";
			case BLUEPRINT_JSON -> DisplaySnbtExporter.exportBlueprintJson(m);
		};
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int boxY = y + 46;
		int boxH = Math.max(40, height - 74);
		StudioThemeRenderer.drawSlotWell(g, x, boxY, width, boxH, false);

		String info = "Length: " + cachedOutput.length() + " chars";
		g.text(font, info, x + width - font.width(info), y + 28, StudioThemeRenderer.textMuted());

		int maxChars = Math.max(20, (width - 12) / 6);
		List<String> lines = wrapText(cachedOutput, maxChars);
		int lineH = 10;
		int maxLines = Math.max(1, (boxH - 8) / lineH);
		int start = Math.min(previewScroll, Math.max(0, lines.size() - maxLines));

		for (int i = 0; i < maxLines && (start + i) < lines.size(); i++) {
			g.text(font, lines.get(start + i), x + 6, boxY + 5 + i * lineH, StudioThemeRenderer.textSecondary());
		}
	}

	private static List<String> wrapText(String text, int maxChars) {
		List<String> out = new java.util.ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		for (String raw : text.split("\n", -1)) {
			int i = 0;
			while (i < raw.length()) {
				int end = Math.min(raw.length(), i + maxChars);
				out.add(raw.substring(i, end));
				i = end;
			}
			if (raw.isEmpty()) out.add("");
		}
		return out;
	}
}
