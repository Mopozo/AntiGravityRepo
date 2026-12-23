package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.BiConsumer;
import java.util.function.IntSupplier;

public class ScuffleHudEditorScreen extends Screen {
	private final Screen parent;

	public ScuffleHudEditorScreen(Screen parent) {
		super(Component.literal("Scuffle HUD Editor"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ScuffleConfig cfg = ScuffleConfig.get();

		this.addRenderableWidget(new DragHandleWidget(
			"Stats Panel",
			() -> cfg.hudStatsX,
			() -> cfg.hudStatsY,
			ScuffleHud::statsWidth,
			() -> ScuffleHud.statsHeight(cfg),
			(nx, ny) -> { cfg.hudStatsX = nx; cfg.hudStatsY = ny; }
		));

		this.addRenderableWidget(new DragHandleWidget(
			"Keystrokes",
			() -> cfg.hudKeystrokesX,
			() -> cfg.hudKeystrokesY,
			ScuffleHud::keystrokesWidth,
			ScuffleHud::keystrokesHeight,
			(nx, ny) -> { cfg.hudKeystrokesX = nx; cfg.hudKeystrokesY = ny; }
		));

		this.addRenderableWidget(new DragHandleWidget(
			"Armor HUD",
			() -> cfg.hudArmorX,
			() -> cfg.hudArmorY,
			ScuffleHud::armorWidth,
			ScuffleHud::armorHeight,
			(nx, ny) -> { cfg.hudArmorX = nx; cfg.hudArmorY = ny; }
		));

		this.addRenderableWidget(new DragHandleWidget(
			"Potions HUD",
			() -> cfg.hudPotionsX,
			() -> cfg.hudPotionsY,
			ScuffleHud::potionsWidth,
			ScuffleHud::potionsHeight,
			(nx, ny) -> { cfg.hudPotionsX = nx; cfg.hudPotionsY = ny; }
		));

		this.addRenderableWidget(new DragHandleWidget(
			"Counters",
			() -> cfg.hudCountersX,
			() -> cfg.hudCountersY,
			ScuffleHud::countersWidth,
			ScuffleHud::countersHeight,
			(nx, ny) -> { cfg.hudCountersX = nx; cfg.hudCountersY = ny; }
		));

		this.addRenderableWidget(new ScuffleButton(
			this.width / 2 - 114, this.height - 34, 108, 22,
			"Reset Layout",
			ScuffleButton.Variant.DEFAULT,
			btn -> {
				cfg.hudStatsX = 8;
				cfg.hudStatsY = 8;
				cfg.hudKeystrokesX = 8;
				cfg.hudKeystrokesY = 114;
				cfg.hudArmorX = 8;
				cfg.hudArmorY = 210;
				cfg.hudPotionsX = 8;
				cfg.hudPotionsY = 242;
				cfg.hudCountersX = 180;
				cfg.hudCountersY = 8;
				ScuffleConfig.save();
				this.rebuildWidgets();
			}
		));

		this.addRenderableWidget(new ScuffleButton(
			this.width / 2 + 6, this.height - 34, 108, 22,
			"Save & Done",
			ScuffleButton.Variant.PRIMARY,
			btn -> onClose()
		));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
		ScuffleThemeRenderer.drawBackdrop(gui, this.width, this.height, true);
		gui.centeredText(
			this.font,
			"Click and drag any HUD box to reposition it",
			this.width / 2,
			10,
			ScuffleThemeRenderer.borderBright()
		);
		ScuffleHud.renderAll(gui, this.minecraft, true);
		super.extractRenderState(gui, mouseX, mouseY, partialTick);
	}

	@Override
	public void onClose() {
		ScuffleConfig.save();
		this.minecraft.setScreenAndShow(this.parent);
	}

	private class DragHandleWidget extends AbstractWidget {
		private final IntSupplier getXPos;
		private final IntSupplier getYPos;
		private final IntSupplier getW;
		private final IntSupplier getH;
		private final BiConsumer<Integer, Integer> setPos;
		private double grabOffsetX;
		private double grabOffsetY;

		DragHandleWidget(
			String label,
			IntSupplier getXPos,
			IntSupplier getYPos,
			IntSupplier getW,
			IntSupplier getH,
			BiConsumer<Integer, Integer> setPos
		) {
			super(getXPos.getAsInt(), getYPos.getAsInt(), getW.getAsInt(), getH.getAsInt(), Component.literal(label));
			this.getXPos = getXPos;
			this.getYPos = getYPos;
			this.getW = getW;
			this.getH = getH;
			this.setPos = setPos;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
			this.setX(getXPos.getAsInt());
			this.setY(getYPos.getAsInt());
			this.setWidth(getW.getAsInt());
			this.setHeight(getH.getAsInt());

			if (isHovered() || ScuffleHudEditorScreen.this.getFocused() == this) {
				gui.outline(getX() - 1, getY() - 1, getWidth() + 2, getHeight() + 2, 0xFFFFFFFF);
			}
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			this.grabOffsetX = event.x() - getX();
			this.grabOffsetY = event.y() - getY();
			ScuffleHudEditorScreen.this.setDragging(true);
		}

		@Override
		protected void onDrag(MouseButtonEvent event, double dx, double dy) {
			int nx = Math.clamp((int) Math.round(event.x() - grabOffsetX), 2, Math.max(2, ScuffleHudEditorScreen.this.width - getWidth() - 2));
			int ny = Math.clamp((int) Math.round(event.y() - grabOffsetY), 2, Math.max(2, ScuffleHudEditorScreen.this.height - getHeight() - 2));
			this.setX(nx);
			this.setY(ny);
			setPos.accept(nx, ny);
		}

		@Override
		public void onRelease(MouseButtonEvent event) {
			ScuffleHudEditorScreen.this.setDragging(false);
			ScuffleConfig.save();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput narration) {
			defaultButtonNarrationText(narration);
		}
	}
}
