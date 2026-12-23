package com.mopo.essentials.client.feature.armorset;

import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.ArmorPreviewWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import com.mopo.fabriclib.client.text.GradientEngine;
import com.mopo.fabriclib.client.text.GradientPresetManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Handles multi-stop leather armor gradients, cached gradient bar rendering, and eyedropper stack sourcing.
 */
final class ArmorSetGradientController {
	private final EditorContext ctx;
	private final ArmorSetState st;

	ArmorSetGradientController(EditorContext ctx, ArmorSetState st) {
		this.ctx = ctx;
		this.st = st;
	}

	void buildArmorGradientPanel(AbstractEditorTab.WidgetAdder adder, int rx, int startY, int rw, int y, int height,
	                             Consumer<Integer> applyDyeCallback) {
		if (st.armorGradOpts.colors.size() < 2) {
			st.armorGradOpts.colors = new ArrayList<>(List.of(0x084CFB, 0xADF3FD));
		}
		if (st.armorGradStopIdx >= st.armorGradOpts.colors.size()) {
			st.armorGradStopIdx = Math.max(0, st.armorGradOpts.colors.size() - 1);
		}

		st.armorGradBarY = startY;
		int curY = startY + 9;

		int stopCount = st.armorGradOpts.colors.size();
		int pmW = 20;
		int stopsAreaW = Math.max(48, rw - pmW * 2 - 6);
		int sGap = 2;
		int chipW = Math.max(18, (stopsAreaW - sGap * Math.max(0, stopCount - 1)) / Math.max(1, stopCount));
		st.armorGradStopBtns.clear();
		for (int i = 0; i < stopCount; i++) {
			final int idx = i;
			int col = st.armorGradOpts.colors.get(i);
			StudioButton sb = new StudioButton(rx + i * (chipW + sGap), curY, chipW, 16, "#" + (i + 1), StudioButton.Variant.CHIP, b -> {
				st.armorGradStopIdx = idx;
				ctx.rebuildActiveTab();
			});
			sb.setGradientBadgeColors(List.of(col, col));
			sb.setSelected(i == st.armorGradStopIdx);
			sb.setTooltipText("Gradient Stop #" + (i + 1) + " (" + GradientEngine.formatHex(col) + ")");
			adder.add(sb);
			st.armorGradStopBtns.add(sb);
		}
		int pmX = rx + stopsAreaW + 3;
		StudioButton addStop = new StudioButton(pmX, curY, pmW, 16, "+", StudioButton.Variant.DEFAULT, b -> {
			if (st.armorGradOpts.colors.size() < 6) {
				st.armorGradOpts.colors.add(Math.min(st.armorGradStopIdx + 1, st.armorGradOpts.colors.size()), st.random.nextInt(0x1000000));
				st.armorGradStopIdx = Math.min(st.armorGradStopIdx + 1, st.armorGradOpts.colors.size() - 1);
				applyArmorGradient(st.armorGradOpts, true);
				ctx.rebuildActiveTab();
			}
		});
		addStop.active = st.armorGradOpts.colors.size() < 6;
		addStop.setTooltipText("Add Gradient Color Stop");
		adder.add(addStop);

		StudioButton delStop = new StudioButton(pmX + pmW + 3, curY, Math.max(pmW, (rx + rw) - (pmX + pmW + 3)), 16, "-", StudioButton.Variant.DANGER, b -> {
			if (st.armorGradOpts.colors.size() > 2) {
				st.armorGradOpts.colors.remove(st.armorGradStopIdx);
				st.armorGradStopIdx = Math.max(0, st.armorGradStopIdx - 1);
				applyArmorGradient(st.armorGradOpts, true);
				ctx.rebuildActiveTab();
			}
		});
		delStop.active = st.armorGradOpts.colors.size() > 2;
		delStop.setTooltipText("Remove Active Stop");
		adder.add(delStop);
		curY += 19;

		List<GradientEngine.GradientPreset> allPresets = collectAllGradientPresets();
		if (!allPresets.isEmpty() && st.armorGradPresetIdx >= allPresets.size()) {
			st.armorGradPresetIdx = 0;
		}
		int spaceW = 52;
		int revW = 36;
		int presetW = Math.max(54, rw - spaceW - revW - 6);
		String spaceShort = switch (st.armorGradOpts.interpolation) {
			case OKLAB -> "Oklab";
			case LINEAR_RGB -> "RGB";
			case HSV -> "HSV";
		};
		adder.add(new StudioButton(rx, curY, spaceW, 16, spaceShort, StudioButton.Variant.DEFAULT, b -> {
			st.armorGradOpts.interpolation = st.armorGradOpts.interpolation.next();
			applyArmorGradient(st.armorGradOpts, true);
			ctx.rebuildActiveTab();
		}).setTooltipText("Interpolation Space: " + st.armorGradOpts.interpolation.label()));

		StudioButton revBtn = new StudioButton(rx + spaceW + 3, curY, revW, 16, "Rev", StudioButton.Variant.CHIP, b -> {
			st.armorGradOpts.reverse = !st.armorGradOpts.reverse;
			applyArmorGradient(st.armorGradOpts, true);
			ctx.rebuildActiveTab();
		});
		revBtn.setSelected(st.armorGradOpts.reverse);
		revBtn.setTooltipText("Reverse Armor Gradient Direction (Bottom -> Top)");
		adder.add(revBtn);

		GradientEngine.GradientPreset curPreset = allPresets.isEmpty() ? null : allPresets.get(st.armorGradPresetIdx);
		String pLabel = curPreset == null ? "Preset" : "Preset: " + curPreset.name();
		StudioButton presetBtn = new StudioButton(rx + spaceW + revW + 6, curY, presetW, 16, pLabel, StudioButton.Variant.CHIP, b -> {
			if (!allPresets.isEmpty()) {
				st.armorGradPresetIdx = (st.armorGradPresetIdx + 1) % allPresets.size();
				GradientEngine.GradientPreset next = allPresets.get(st.armorGradPresetIdx);
				st.armorGradOpts.colors = new ArrayList<>(next.colors());
				st.armorGradStopIdx = 0;
				applyArmorGradient(st.armorGradOpts, true);
				ctx.rebuildActiveTab();
			}
		});
		if (curPreset != null) presetBtn.setGradientBadgeColors(curPreset.colors());
		presetBtn.setTooltipText("Cycle Custom & Built-in Gradient Presets (applies live)");
		adder.add(presetBtn);
		curY += 19;

		int doneY = y + height - 20;
		int pickerH = Math.max(56, doneY - 3 - curY);
		int activeRgb = st.armorGradOpts.colors.get(st.armorGradStopIdx);
		st.armorGradPicker = adder.add(new StudioColorPicker(rx, curY, rw, pickerH, activeRgb, rgb -> {
			st.armorGradOpts.colors.set(st.armorGradStopIdx, rgb);
			if (st.armorGradStopIdx >= 0 && st.armorGradStopIdx < st.armorGradStopBtns.size()) {
				StudioButton sb = st.armorGradStopBtns.get(st.armorGradStopIdx);
				sb.setGradientBadgeColors(List.of(rgb, rgb));
				sb.setTooltipText("Gradient Stop #" + (st.armorGradStopIdx + 1) + " (" + GradientEngine.formatHex(rgb) + ")");
			}
			if (st.dyeGradBtn != null) st.dyeGradBtn.setGradientBadgeColors(st.armorGradOpts.colors);
			applyArmorGradient(st.armorGradOpts, false);
		}).setItemStacksSupplier(this::getEyedropperStacks)
				.setOnCommit(() -> applyArmorGradient(st.armorGradOpts, true)));

		int halfR = (rw - 4) / 2;
		adder.add(new StudioButton(rx, doneY, halfR, 18, "Clear Dye", StudioButton.Variant.DANGER, b -> applyDyeCallback.accept(null)));
		adder.add(new StudioButton(rx + halfR + 4, doneY, halfR, 18, "Done", StudioButton.Variant.DEFAULT, b -> {
			st.dyeGradientOpen = false;
			ctx.rebuildActiveTab();
		}));
	}

	private List<GradientEngine.GradientPreset> collectAllGradientPresets() {
		List<GradientEngine.GradientPreset> out = new ArrayList<>();
		for (var cp : GradientPresetManager.listPresets()) {
			if (cp.colors != null && cp.colors.size() >= 2) {
				out.add(new GradientEngine.GradientPreset(cp.name, cp.colors));
			}
		}
		out.addAll(GradientEngine.PRESETS);
		return out;
	}

	List<ItemStack> getEyedropperStacks() {
		List<ItemStack> stacks = new ArrayList<>();
		for (EquipmentSlot slot : ArmorPreviewWidget.GEAR_SLOTS) {
			if (st.selectedTargets.contains(slot)) {
				ItemStack s = ctx.getArmorPiece(slot);
				if (!s.isEmpty()) stacks.add(s);
			}
		}
		if (stacks.isEmpty()) {
			for (EquipmentSlot slot : ArmorPreviewWidget.ARMOR_SLOTS) {
				ItemStack s = ctx.getArmorPiece(slot);
				if (!s.isEmpty()) stacks.add(s);
			}
		}
		if (stacks.isEmpty() && !ctx.getWorkingStack().isEmpty()) {
			stacks.add(ctx.getWorkingStack());
		}
		return stacks;
	}

	int applyArmorGradient(GradientEngine.GradientOptions opts, boolean notifyStatus) {
		if (opts == null || opts.colors == null || opts.colors.isEmpty()) return 0;
		List<EquipmentSlot> candidates = st.getArmorTargets();
		if (candidates.isEmpty()) candidates = List.of(ArmorPreviewWidget.ARMOR_SLOTS);
		List<EquipmentSlot> dyeableSlots = new ArrayList<>();
		int skippedNonDyeable = 0;
		for (EquipmentSlot slot : candidates) {
			ItemStack piece = ctx.getArmorPiece(slot);
			if (piece.isEmpty()) continue;
			if (ArmorSetState.isDyeableArmor(piece)) {
				dyeableSlots.add(slot);
			} else {
				skippedNonDyeable++;
			}
		}
		if (dyeableSlots.isEmpty()) {
			if (notifyStatus) {
				ctx.showStatus(skippedNonDyeable > 0
						? "No dyeable armor pieces selected (select Leather armor)."
						: "Equip dyeable armor pieces (e.g. Leather) to apply a gradient.", true);
			}
			return 0;
		}
		int n = dyeableSlots.size();
		for (int i = 0; i < n; i++) {
			EquipmentSlot slot = dyeableSlots.get(i);
			double t = n == 1 ? 0.0 : i / (double) (n - 1);
			int rgb = GradientEngine.sampleGradient(opts.colors, t, opts) & 0xFFFFFF;
			ItemStack piece = ctx.getArmorPiece(slot);
			piece.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
			ctx.setArmorPiece(slot, piece);
		}
		if (notifyStatus) {
			String msg = "Applied armor gradient across " + n + " dyeable piece(s)"
					+ (skippedNonDyeable > 0 ? " (skipped " + skippedNonDyeable + " non-dyeable)." : "!");
			ctx.showStatus(msg, false);
		}
		return n;
	}

	void renderGradientBar(GuiGraphicsExtractor g, int rx, int rw) {
		long gSig = 1469598103934665603L;
		for (int c : st.armorGradOpts.colors) gSig = (gSig ^ c) * 1099511628211L;
		gSig = (gSig ^ st.armorGradOpts.interpolation.ordinal()) * 1099511628211L;
		gSig = (gSig ^ (st.armorGradOpts.reverse ? 1 : 0)) * 1099511628211L;
		int segs = st.cachedArmorGradBarArgb.length;
		if (gSig != st.cachedArmorGradSig) {
			st.cachedArmorGradSig = gSig;
			for (int i = 0; i < segs; i++) {
				double t = i / (double) (segs - 1);
				st.cachedArmorGradBarArgb[i] = 0xFF000000 | GradientEngine.sampleGradient(st.armorGradOpts.colors, t, st.armorGradOpts);
			}
		}
		int barH = 6;
		for (int i = 0; i < segs; i++) {
			int sx0 = rx + (i * rw) / segs;
			int sx1 = rx + ((i + 1) * rw) / segs;
			if (sx1 > sx0) {
				g.fill(sx0, st.armorGradBarY, sx1, st.armorGradBarY + barH, st.cachedArmorGradBarArgb[i]);
			}
		}
		g.outline(rx, st.armorGradBarY, rw, barH, StudioThemeRenderer.borderBright());
	}
}
