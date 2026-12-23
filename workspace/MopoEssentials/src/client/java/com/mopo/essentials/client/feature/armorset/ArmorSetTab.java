package com.mopo.essentials.client.feature.armorset;

import com.mopo.essentials.client.config.EditorConfig;
import com.mopo.essentials.client.feature.editor.AbstractEditorTab;
import com.mopo.essentials.client.feature.editor.EditorContext;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.ArmorPreviewWidget;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.text.GradientEngine;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 3D Armor Set & Gear preview tab hosting Set & Style, Head Search, and Saved Sets sub-views.
 */
public class ArmorSetTab extends AbstractEditorTab {
	private final ArmorSetState st = new ArmorSetState();
	private final ArmorSetGradientController gradientController;
	private final ArmorSetHeadSearchView headSearchView;
	private final ArmorSetSavedSetsView savedSetsView;
	private final ArmorSetStyleView styleView;

	public ArmorSetTab(EditorContext ctx) {
		super(ctx);
		this.gradientController = new ArmorSetGradientController(ctx, st);
		this.headSearchView = new ArmorSetHeadSearchView(ctx, st);
		this.savedSetsView = new ArmorSetSavedSetsView(ctx, st);
		this.styleView = new ArmorSetStyleView(ctx, st, gradientController, savedSetsView);
		headSearchView.refreshHeadCatalogResults();
	}

	public static boolean isDyeableArmor(ItemStack stack) {
		return ArmorSetState.isDyeableArmor(stack);
	}

	public int applyArmorGradient(GradientEngine.GradientOptions opts, boolean notifyStatus) {
		return gradientController.applyArmorGradient(opts, notifyStatus);
	}

	@Override
	protected void build(Font font, WidgetAdder adder) {
		int leftW = Math.clamp(width / 3 + 10, Math.min(118, width / 3), 168);
		int rightX = x + leftW + 8;
		int rightW = Math.max(80, width - leftW - 8);

		int leftBtnH = height < 210 ? 15 : 18;
		int leftBtnGap = height < 210 ? 2 : 3;
		int leftBtnsTotal = leftBtnH * 5 + leftBtnGap * 4 + 4;
		int previewH = Math.max(66, height - leftBtnsTotal);
		st.previewWidget = adder.add(new ArmorPreviewWidget(x, y, leftW, previewH, ctx::getArmorPiece, slot -> {}));
		st.previewWidget.setOnSelectSlotWithAlt((slot, altDown) -> {
			if (altDown) {
				if (st.selectedTargets.contains(slot)) {
					st.selectedTargets.remove(slot);
					if (st.selectedSlot == slot && !st.selectedTargets.isEmpty()) {
						st.selectedSlot = st.selectedTargets.iterator().next();
					}
				} else {
					st.selectedTargets.add(slot);
					st.selectedSlot = slot;
				}
			} else {
				st.selectedSlot = slot;
				st.selectedTargets.clear();
				st.selectedTargets.add(slot);
			}
			if (ArmorSetState.isHandSlot(slot)) {
				ItemStack cur = ctx.getArmorPiece(slot);
				if (!cur.isEmpty()) {
					st.handItemDraft = BuiltInRegistries.ITEM.getKey(cur.getItem()).toString();
				}
			}
			ctx.rebuildActiveTab();
		});
		st.previewWidget.setSelectedSlot(st.selectedSlot);
		st.previewWidget.setTargetSlots(st.selectedTargets);
		st.previewWidget.setAutoSpin(st.autoSpin);
		st.previewWidget.setUsePlayerModel(EditorConfig.get().armorPreviewUsePlayer);

		int halfL = (leftW - 4) / 2;
		int ly = y + previewH + 4;
		int lStep = leftBtnH + leftBtnGap;
		StudioButton spinBtn = new StudioButton(x, ly, halfL, leftBtnH, st.autoSpin ? "Spin: ON" : "Spin: OFF", StudioButton.Variant.CHIP, b -> {
			st.autoSpin = !st.autoSpin;
			st.previewWidget.setAutoSpin(st.autoSpin);
			ctx.rebuildActiveTab();
		});
		spinBtn.setSelected(st.autoSpin);
		adder.add(spinBtn);

		adder.add(new StudioButton(x + halfL + 4, ly, leftW - halfL - 4, leftBtnH, "Reset", StudioButton.Variant.DEFAULT, b -> {
			st.autoSpin = false;
			st.previewWidget.resetPose();
			ctx.rebuildActiveTab();
		}).setTooltipText("Reset Preview Rotation"));
		ly += lStep;

		boolean usePlayer = EditorConfig.get().armorPreviewUsePlayer;
		StudioButton modelBtn = new StudioButton(x, ly, leftW, leftBtnH,
				usePlayer ? "Model: Player" : "Model: Armor Stand",
				StudioButton.Variant.CHIP, b -> {
					EditorConfig cfg = EditorConfig.get();
					cfg.armorPreviewUsePlayer = !cfg.armorPreviewUsePlayer;
					EditorConfig.save();
					st.previewWidget.setUsePlayerModel(cfg.armorPreviewUsePlayer);
					ctx.showStatus(cfg.armorPreviewUsePlayer
							? "Preview model: Player"
							: "Preview model: Armor Stand (No Animation)", false);
					ctx.rebuildActiveTab();
				});
		modelBtn.setSelected(!usePlayer);
		modelBtn.setTooltipText("Toggle between your Player model and a static Armor Stand (no animation)");
		adder.add(modelBtn);
		ly += lStep;

		boolean headIsSkull = ctx.getArmorPiece(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD);
		adder.add(new StudioButton(x, ly, halfL, leftBtnH, headIsSkull ? "Use Helm" : "Use Head", StudioButton.Variant.DEFAULT, b ->
				styleView.toggleHelmetToPlayerHead())
				.setTooltipText(headIsSkull ? "Switch to Armor Helmet" : "Switch Helmet Slot to Player Head"));
		adder.add(new StudioButton(x + halfL + 4, ly, leftW - halfL - 4, leftBtnH, "Edit Item", StudioButton.Variant.DEFAULT, b ->
				ctx.openArmorPieceInEditor(st.selectedSlot))
				.setTooltipText("Open Selected Piece in Main Editor"));
		ly += lStep;

		adder.add(new StudioButton(x, ly, halfL, leftBtnH, "Load Gear", StudioButton.Variant.DEFAULT, b -> {
			ctx.loadEquippedArmorSet();
			ctx.showStatus("Loaded equipped armor, mainhand, and offhand.", false);
			ctx.rebuildActiveTab();
		}).setTooltipText("Load Worn Armor, Mainhand & Offhand"));
		adder.add(new StudioButton(x + halfL + 4, ly, leftW - halfL - 4, leftBtnH, "Clear Slot", StudioButton.Variant.DANGER, b -> {
			ctx.setArmorPiece(st.selectedSlot, ItemStack.EMPTY);
			ctx.showStatus("Cleared " + ArmorSetState.slotDisplayName(st.selectedSlot) + " slot.", false);
			ctx.rebuildActiveTab();
		}));
		ly += lStep;

		adder.add(new StudioButton(x, ly, leftW, Math.max(15, (y + height) - ly), "Wear Full Set", StudioButton.Variant.PRIMARY, b ->
				savedSetsView.applyFullSetToPlayer())
				.setTooltipText("Equip Armor Set, Mainhand & Offhand onto Player"));

		ArmorSetState.SubMode[] modes = ArmorSetState.SubMode.values();
		int gapM = 3;
		int mW = (rightW - gapM * (modes.length - 1)) / modes.length;
		for (int i = 0; i < modes.length; i++) {
			ArmorSetState.SubMode m = modes[i];
			StudioButton mb = new StudioButton(rightX + i * (mW + gapM), y, mW, 18, m.label, StudioButton.Variant.CHIP, b -> {
				st.subMode = m;
				ctx.rebuildActiveTab();
			});
			mb.setSelected(st.subMode == m);
			adder.add(mb);
		}

		int ry = y + 23;
		switch (st.subMode) {
			case STYLE -> styleView.buildStyleSubView(font, adder, rightX, ry, rightW, y, height);
			case HEADS -> headSearchView.buildHeadSearchSubView(font, adder, rightX, ry, rightW, y, height);
			case SETS -> savedSetsView.buildSavedSetsSubView(font, adder, rightX, ry, rightW, y, height);
		}
	}

	@Override
	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		int leftW = Math.clamp(width / 3 + 10, Math.min(118, width / 3), 168);
		int rx = x + leftW + 8;
		int rw = Math.max(80, width - leftW - 8);
		int ry = y + 23;

		if (st.subMode == ArmorSetState.SubMode.STYLE) {
			if (st.isHandOnlyMode()) {
				String title = font.plainSubstrByWidth(st.formatTargetSummary() + " Material & Presets", rw);
				g.text(font, title, rx, ry + 21, StudioThemeRenderer.textSecondary(), false);
				g.text(font, "Custom Item Identifier", rx, ry + 113, StudioThemeRenderer.textSecondary(), false);
				g.text(font, "Quick Hand Options", rx, ry + 147, StudioThemeRenderer.textSecondary(), false);
			} else {
				String matHeader = font.plainSubstrByWidth("Armor Material • " + st.formatTargetSummary(), rw);
				g.text(font, matHeader, rx, ry + 21, StudioThemeRenderer.textSecondary(), false);
				g.text(font, "Leather Dye Color", rx, ry + 71, StudioThemeRenderer.textSecondary(), false);
				if (st.dyeGradientOpen && st.armorGradBarY > 0) {
					gradientController.renderGradientBar(g, rx, rw);
				} else if (!st.dyeColorPickerOpen) {
					g.text(font, "Armor Trim", rx, ry + 121, StudioThemeRenderer.textSecondary(), false);
					g.text(font, "Quick Set Options", rx, ry + 173, StudioThemeRenderer.textSecondary(), false);
				}
			}
		} else if (st.subMode == ArmorSetState.SubMode.HEADS) {
			int botY = y + height - 20;
			if (!st.selectedHeadPreview.isEmpty()) {
				g.fill(rx, botY, rx + 19, botY + 19, 0xDD141822);
				g.outline(rx, botY, 19, 19, StudioThemeRenderer.borderBright());
				g.item(st.selectedHeadPreview, rx + 1, botY + 1);
				String title = st.selectedHead != null ? st.selectedHead.name : st.selectedHeadPreview.getHoverName().getString();
				g.text(font, font.plainSubstrByWidth(title, Math.max(20, rw - 190)), rx + 24, botY + 6, StudioThemeRenderer.textPrimary(), false);
			} else {
				g.text(font, font.plainSubstrByWidth("Click any head to equip", Math.max(20, rw - 166)), rx, botY + 6, StudioThemeRenderer.textMuted(), false);
			}
		}
	}
}
