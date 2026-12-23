package com.mopo.essentials.client.feature.rgb;

import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.gui.widget.StudioSlider;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Birdflop-style RGB gradient editor with cached live spectrum rendering, stop controls, and format exporters.
 */
public class RgbStudioTab extends AbstractEditorTab {
	private final GradientEngine.GradientOptions options = new GradientEngine.GradientOptions();
	private final Random random = new Random();
	private final RgbPresetBrowser presetBrowser;
	private int selectedStop = 0;

	private StudioTextBox textInput;
	private StudioTextBox hexInput;
	private StudioColorPicker colorPicker;
	private final List<StudioButton> stopButtons = new ArrayList<>();
	private boolean pickerUndoRecorded = false;
	private boolean textUndoRecorded = false;
	private boolean updatingHexUi = false;

	private int previewBoxY;
	private int gradientBarY;

	// Render caches so renderOverlay() does ZERO Oklab/Component allocations while idle
	private long cachedRenderSig = Long.MIN_VALUE;
	private String cachedPreviewText = null;
	private Component cachedPreviewComponent = Component.empty();
	private int cachedPreviewTextWidth = 0;
	private final int[] cachedBarArgb = new int[64];

	public RgbStudioTab(EditorContext ctx) {
		super(ctx);
		options.resetItalic = EditorConfig.get().autoResetItalic;
		this.presetBrowser = new RgbPresetBrowser(ctx);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		if (selectedStop >= options.colors.size()) {
			selectedStop = Math.max(0, options.colors.size() - 1);
		}
		if (ctx.getRgbDraftText().isEmpty()) {
			ctx.setRgbDraftText(ctx.getWorkingStack().getHoverName().getString());
		}

		int curY = y;

		textUndoRecorded = false;
		textInput = adder.add(new StudioTextBox(font, x, curY, width, 20, "Enter gradient text..."));
		textInput.setValue(ctx.getRgbDraftText());
		textInput.setResponder(s -> {
			ctx.setRgbDraftText(s);
			applyGradientLiveToItem(!textUndoRecorded);
			textUndoRecorded = true;
		});
		curY += 23;

		previewBoxY = curY;
		curY += 24;
		gradientBarY = curY;
		curY += 10;

		int stopCount = options.colors.size();
		int maxStopChips = Math.min(8, stopCount);
		int plusMinusW = 42;
		int arrowW = 24;
		int stopMgmtW = plusMinusW * 2 + arrowW * 2 + 9;
		int stopsAreaW = Math.max(60, width - stopMgmtW - 6);
		int chipW = Math.max(22, (stopsAreaW - Math.max(0, maxStopChips - 1) * 3) / Math.max(1, maxStopChips));

		pickerUndoRecorded = false;
		stopButtons.clear();
		for (int i = 0; i < maxStopChips; i++) {
			final int idx = i;
			int rgb = options.colors.get(i);
			StudioButton stopBtn = new StudioButton(x + i * (chipW + 3), curY, chipW, 18, "#" + (i + 1), StudioButton.Variant.CHIP, b -> {
				selectedStop = idx;
				ctx.rebuildActiveTab();
			});
			stopBtn.setGradientBadgeColors(List.of(rgb, rgb));
			stopBtn.setSelected(i == selectedStop);
			stopBtn.setTooltipText("Color Stop #" + (i + 1) + " (" + GradientEngine.formatHex(rgb) + ")");
			adder.add(stopBtn);
			stopButtons.add(stopBtn);
		}

		int mgmtX = x + stopsAreaW + 6;
		adder.add(new StudioButton(mgmtX, curY, plusMinusW, 18, "+Stop", StudioButton.Variant.DEFAULT, b -> {
			if (options.colors.size() < 8) {
				int nextColor = random.nextInt(0x1000000);
				options.colors.add(Math.min(selectedStop + 1, options.colors.size()), nextColor);
				selectedStop = Math.min(selectedStop + 1, options.colors.size() - 1);
				applyGradientLiveToItem(true);
				ctx.rebuildActiveTab();
			} else {
				ctx.showStatus("Max 8 stops in strip.", true);
			}
		}).setTooltipText("Add Color Stop"));
		adder.add(new StudioButton(mgmtX + plusMinusW + 3, curY, plusMinusW, 18, "-Stop", StudioButton.Variant.DANGER, b -> {
			if (options.colors.size() > 2) {
				options.colors.remove(selectedStop);
				selectedStop = Math.min(selectedStop, options.colors.size() - 1);
				applyGradientLiveToItem(true);
				ctx.rebuildActiveTab();
			} else {
				ctx.showStatus("Need at least 2 color stops.", true);
			}
		}).setTooltipText("Remove Selected Stop"));
		adder.add(new StudioButton(mgmtX + plusMinusW * 2 + 6, curY, arrowW, 18, "<", StudioButton.Variant.DEFAULT, b -> {
			if (selectedStop > 0) {
				Collections.swap(options.colors, selectedStop, selectedStop - 1);
				selectedStop--;
				applyGradientLiveToItem(true);
				ctx.rebuildActiveTab();
			}
		}).setTooltipText("Move Stop Left"));
		adder.add(new StudioButton(mgmtX + plusMinusW * 2 + arrowW + 9, curY, arrowW, 18, ">", StudioButton.Variant.DEFAULT, b -> {
			if (selectedStop < options.colors.size() - 1) {
				Collections.swap(options.colors, selectedStop, selectedStop + 1);
				selectedStop++;
				applyGradientLiveToItem(true);
				ctx.rebuildActiveTab();
			}
		}).setTooltipText("Move Stop Right"));
		curY += 23;

		int bottomY = y + height - 42;

		int leftColW = Math.min(148, Math.max(115, width / 3));
		int rightColX = x + leftColW + 8;
		int rightColW = width - leftColW - 8;

		int currentRgb = options.colors.get(selectedStop);
		int pickerH = Math.max(70, Math.min(118, (bottomY - 26) - curY));
		colorPicker = adder.add(new StudioColorPicker(x, curY, leftColW, pickerH, currentRgb, rgb -> {
			options.colors.set(selectedStop, rgb);
			updateSelectedStopButton(rgb);
			if (!updatingHexUi && hexInput != null && !hexInput.isFocused()) {
				updatingHexUi = true;
				try {
					hexInput.setValue(GradientEngine.formatHex(rgb));
				} finally {
					updatingHexUi = false;
				}
			}
			applyGradientLiveToItem(!pickerUndoRecorded);
			pickerUndoRecorded = true;
		}).setItemStackSupplier(ctx::getWorkingStack)
				.setOnCommit(() -> {
			if (pickerUndoRecorded) {
				pickerUndoRecorded = false;
				ctx.showStatus("Updated gradient color on item!", false);
			}
		}));

		hexInput = adder.add(new StudioTextBox(font, x, curY + pickerH + 4, leftColW, 18, "#RRGGBB"));
		hexInput.setValue(GradientEngine.formatHex(currentRgb));
		hexInput.setResponder(s -> {
			if (updatingHexUi) return;
			Integer parsed = GradientEngine.tryParseHex(s);
			if (parsed != null) {
				options.colors.set(selectedStop, parsed);
				updateSelectedStopButton(parsed);
				if (colorPicker != null) colorPicker.setRgb(parsed, false);
				applyGradientLiveToItem(true);
			}
		});

		int ry = curY;
		int rHalf = (rightColW - 4) / 2;
		adder.add(new StudioButton(rightColX, ry, rHalf, 18, "Space: " + options.interpolation.label(), StudioButton.Variant.DEFAULT, b -> {
			options.interpolation = options.interpolation.next();
			applyGradientLiveToItem(true);
			ctx.rebuildActiveTab();
		}));
		adder.add(new StudioButton(rightColX + rHalf + 4, ry, rHalf, 18, "Loop: " + options.loopMode.label(), StudioButton.Variant.DEFAULT, b -> {
			options.loopMode = options.loopMode.next();
			applyGradientLiveToItem(true);
			ctx.rebuildActiveTab();
		}));
		ry += 20;

		adder.add(new StudioSlider(rightColX, ry, rHalf, 18, "Phase", 0.0, 1.0, options.phase, 0.01, false, v -> {
			options.phase = v;
			applyGradientLiveToItem(false);
		}));
		adder.add(new StudioSlider(rightColX + rHalf + 4, ry, rHalf, 18, "Step", 1, 6, options.stepSize, 1, true, v -> {
			options.stepSize = (int) Math.round(v);
			applyGradientLiveToItem(false);
		}));
		ry += 20;

		String[] fmtLabels = {"B", "I", "U", "S", "Obf", "Rev", "Rand"};
		String[] fmtTooltips = {"Bold", "Italic", "Underline", "Strikethrough", "Obfuscated", "Reverse Gradient", "Randomize Colors"};
		int fmtGap = 3;
		int biusW = rightColW >= 340 ? 32 : 24;
		int wordW = (rightColW - biusW * 4 - fmtGap * 6) / 3;
		int fx = rightColX;
		for (int i = 0; i < fmtLabels.length; i++) {
			final int idx = i;
			int fw = i < 4 ? biusW : wordW;
			boolean sel = switch (i) {
				case 0 -> options.bold;
				case 1 -> options.italic;
				case 2 -> options.underlined;
				case 3 -> options.strikethrough;
				case 4 -> options.obfuscated;
				case 5 -> options.reverse;
				default -> false;
			};
			StudioButton fb = new StudioButton(fx, ry, fw, 17, fmtLabels[i], StudioButton.Variant.CHIP, b -> {
				switch (idx) {
					case 0 -> options.bold = !options.bold;
					case 1 -> options.italic = !options.italic;
					case 2 -> options.underlined = !options.underlined;
					case 3 -> options.strikethrough = !options.strikethrough;
					case 4 -> options.obfuscated = !options.obfuscated;
					case 5 -> options.reverse = !options.reverse;
					case 6 -> {
						int count = 2 + random.nextInt(3);
						options.colors.clear();
						for (int k = 0; k < count; k++) options.colors.add(random.nextInt(0x1000000));
						selectedStop = 0;
						presetBrowser.clearSelection();
					}
				}
				applyGradientLiveToItem(true);
				ctx.rebuildActiveTab();
			});
			fb.setSelected(sel);
			fb.setTooltipText(fmtTooltips[i]);
			adder.add(fb);
			fx += fw + fmtGap;
		}
		ry += 20;

		presetBrowser.build(font, adder, rightColX, ry, rightColW, bottomY, options, () -> {
			selectedStop = 0;
			applyGradientLiveToItem(true);
			ctx.rebuildActiveTab();
		});

		int applyCount = 3;
		int aW = (width - 8) / applyCount;
		boolean targetingName = ctx.getRgbLoreTarget() < 0;
		StudioButton targetNameBtn = new StudioButton(x, bottomY, aW, 19,
				targetingName ? "Editing: Name" : "Target: Name", StudioButton.Variant.CHIP, b -> {
			ctx.setRgbLoreTarget(-1);
			applyGradientLiveToItem(true);
			ctx.showStatus("Live-editing Item Name gradient.", false);
			ctx.rebuildActiveTab();
		});
		targetNameBtn.setSelected(targetingName);
		adder.add(targetNameBtn);

		String loreTargetLabel = !targetingName
				? "Lore #" + (ctx.getRgbLoreTarget() + 1) + " (+New)"
				: "+ New Lore Line";
		StudioButton loreBtn = new StudioButton(x + aW + 4, bottomY, aW, 19, loreTargetLabel, StudioButton.Variant.CHIP, b -> {
			Component comp = GradientEngine.toComponent(ctx.getRgbDraftText(), options);
			ctx.mutateStack(s -> {
				ItemLore cur = s.get(DataComponents.LORE);
				List<Component> lines = cur == null ? new ArrayList<>() : new ArrayList<>(cur.lines());
				lines.add(comp);
				ctx.setRgbLoreTarget(lines.size() - 1);
				s.set(DataComponents.LORE, new ItemLore(lines));
			}, true);
			ctx.showStatus("Added Lore #" + (ctx.getRgbLoreTarget() + 1) + " (now live-editing).", false);
			ctx.rebuildActiveTab();
		});
		loreBtn.setSelected(!targetingName);
		adder.add(loreBtn);

		StudioButton armorGradBtn = new StudioButton(x + (aW + 4) * 2, bottomY, aW, 19, "Armor Gradient", StudioButton.Variant.PRIMARY, b -> {
			ctx.applyGradientToArmor(options, true);
		});
		armorGradBtn.setGradientBadgeColors(options.colors);
		armorGradBtn.setTooltipText("Dye selected dyeable armor pieces (Head -> Feet) with this gradient");
		adder.add(armorGradBtn);

		int copyY = bottomY + 22;
		int cW = (width - 16) / 5;
		adder.add(new StudioButton(x, copyY, cW, 18, "MiniMessage", StudioButton.Variant.DEFAULT, b ->
				copy(GradientEngine.toMiniMessage(ctx.getRgbDraftText(), options), "MiniMessage"))
				.setTooltipText("Copy MiniMessage Format"));
		adder.add(new StudioButton(x + (cW + 4), copyY, cW, 18, "Legacy &#", StudioButton.Variant.DEFAULT, b ->
				copy(GradientEngine.toLegacyAmpersandHex(ctx.getRgbDraftText(), options), "Legacy &#Hex"))
				.setTooltipText("Copy Legacy &#RRGGBB Format"));
		adder.add(new StudioButton(x + (cW + 4) * 2, copyY, cW, 18, "Spigot &x", StudioButton.Variant.DEFAULT, b ->
				copy(GradientEngine.toSpigotHex(ctx.getRgbDraftText(), options), "Spigot &x"))
				.setTooltipText("Copy Spigot &x Hex Format"));
		adder.add(new StudioButton(x + (cW + 4) * 3, copyY, cW, 18, "Section §x", StudioButton.Variant.DEFAULT, b ->
				copy(GradientEngine.toSectionHex(ctx.getRgbDraftText(), options), "Section §x"))
				.setTooltipText("Copy Vanilla Section §x Format"));
		adder.add(new StudioButton(x + (cW + 4) * 4, copyY, cW, 18, "Copy JSON", StudioButton.Variant.DEFAULT, b ->
				copy(GradientEngine.toComponentJson(ctx.getRgbDraftText(), options, ctx.registries()), "Component JSON"))
				.setTooltipText("Copy Raw Text Component JSON"));
	}

	private void updateSelectedStopButton(int rgb) {
		if (selectedStop >= 0 && selectedStop < stopButtons.size()) {
			StudioButton btn = stopButtons.get(selectedStop);
			btn.setGradientBadgeColors(List.of(rgb, rgb));
			btn.setTooltipText("Color Stop #" + (selectedStop + 1) + " (" + GradientEngine.formatHex(rgb) + ")");
		}
	}

	private void applyGradientLiveToItem(boolean recordUndo) {
		var comp = GradientEngine.toComponent(ctx.getRgbDraftText(), options);
		int target = ctx.getRgbLoreTarget();
		if (target >= 0) {
			ctx.mutateStack(s -> {
				ItemLore cur = s.get(DataComponents.LORE);
				List<Component> lines = cur == null ? new ArrayList<>() : new ArrayList<>(cur.lines());
				if (target < lines.size()) {
					lines.set(target, GradientEngine.preserveCustomFonts(lines.get(target), comp));
				} else {
					lines.add(comp);
					ctx.setRgbLoreTarget(lines.size() - 1);
				}
				s.set(DataComponents.LORE, new ItemLore(lines));
			}, recordUndo);
		} else {
			ctx.mutateStack(s -> s.set(DataComponents.CUSTOM_NAME, GradientEngine.preserveCustomFonts(s.get(DataComponents.CUSTOM_NAME), comp)), recordUndo);
		}
	}

	private void copy(String value, String label) {
		Minecraft.getInstance().keyboardHandler.setClipboard(value);
		ctx.showStatus("Copied " + label + " to clipboard!", false);
	}

	private long computeRenderSignature(String txt) {
		long h = 1469598103934665603L;
		h = (h ^ txt.hashCode()) * 1099511628211L;
		for (int c : options.colors) {
			h = (h ^ c) * 1099511628211L;
		}
		h = (h ^ options.interpolation.ordinal()) * 1099511628211L;
		h = (h ^ options.loopMode.ordinal()) * 1099511628211L;
		h = (h ^ Double.doubleToLongBits(options.phase)) * 1099511628211L;
		h = (h ^ options.stepSize) * 1099511628211L;
		int flags = (options.reverse ? 1 : 0)
				| (options.bold ? 2 : 0)
				| (options.italic ? 4 : 0)
				| (options.underlined ? 8 : 0)
				| (options.strikethrough ? 16 : 0)
				| (options.obfuscated ? 32 : 0)
				| (options.resetItalic ? 64 : 0);
		h = (h ^ flags) * 1099511628211L;
		return h;
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		StudioThemeRenderer.drawPanel(g, x, previewBoxY, width, 22, StudioThemeRenderer.slotWellBg(), StudioThemeRenderer.borderSubtle());
		String txt = ctx.getRgbDraftText();
		if (txt.isEmpty()) txt = "Sample Gradient Text";
		long sig = computeRenderSignature(txt);
		if (sig != cachedRenderSig || !txt.equals(cachedPreviewText)) {
			cachedRenderSig = sig;
			cachedPreviewText = txt;
			cachedPreviewComponent = GradientEngine.toComponent(txt, options);
			cachedPreviewTextWidth = font.width(cachedPreviewComponent);
			int segs = cachedBarArgb.length;
			for (int i = 0; i < segs; i++) {
				double t = i / (double) (segs - 1);
				cachedBarArgb[i] = 0xFF000000 | GradientEngine.sampleGradient(options.colors, t, options);
			}
		}

		g.enableScissor(x + 2, previewBoxY + 1, x + width - 2, previewBoxY + 21);
		g.centeredText(font, cachedPreviewComponent, x + width / 2, previewBoxY + (22 - font.lineHeight) / 2 + 1, 0xFFFFFFFF);
		if (cachedPreviewTextWidth > width - 10) {
			g.fill(x + width - 10, previewBoxY + 1, x + width - 1, previewBoxY + 21, 0xAA0E1016);
		}
		g.disableScissor();

		int barH = 6;
		int segs = cachedBarArgb.length;
		for (int i = 0; i < segs; i++) {
			int sx0 = x + (i * width) / segs;
			int sx1 = x + ((i + 1) * width) / segs;
			if (sx1 > sx0) {
				g.fill(sx0, gradientBarY, sx1, gradientBarY + barH, cachedBarArgb[i]);
			}
		}
		g.outline(x, gradientBarY, width, barH, StudioThemeRenderer.borderBright());

		presetBrowser.renderEmptyHint(g, font);
	}
}
