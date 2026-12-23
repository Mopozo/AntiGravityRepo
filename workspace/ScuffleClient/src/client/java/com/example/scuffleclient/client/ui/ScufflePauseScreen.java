package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

public class ScufflePauseScreen extends Screen {
	private final boolean showPauseMenu;
	private long openTimeMs;

	public ScufflePauseScreen(boolean showPauseMenu) {
		super(Component.literal("Game Menu"));
		this.showPauseMenu = showPauseMenu;
	}

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
		if (!this.showPauseMenu) return;

		int cx = this.width / 2;
		int y = this.height / 2 - 44;
		int fullW = 224;
		int halfW = 109;
		int h = 22;

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y, fullW, h,
			"Back to Game",
			ScuffleButton.Variant.PRIMARY,
			btn -> {
				this.minecraft.gui.setScreen(null);
				this.minecraft.mouseHandler.grabMouse();
			}
		));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 27, fullW, h,
			"Scuffle Client Settings",
			ScuffleButton.Variant.CHIP,
			btn -> this.minecraft.setScreenAndShow(new ScuffleCustomizeScreen(this))
		).setSelected(true));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 54, halfW, h,
			"Friends & Chat",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new ScuffleFriendsScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx + 3, y + 54, halfW, h,
			"HUD Editor",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new ScuffleHudEditorScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 81, fullW, h,
			"Minecraft Options",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new OptionsScreen(this, this.minecraft.options))
		));

		String disconnectLabel = this.minecraft.isLocalServer()
			? "Save and Quit to Title"
			: "Disconnect";
		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 108, fullW, h,
			disconnectLabel,
			ScuffleButton.Variant.DEFAULT,
			btn -> {
				btn.active = false;
				this.minecraft.getReportingContext().draftReportHandled(
					this.minecraft,
					this,
					() -> this.minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE),
					true
				);
			}
		));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
		ScuffleConfig cfg = ScuffleConfig.get();
		ScuffleThemeRenderer.drawBackdrop(gui, this.width, this.height, true);

		float prog = ScuffleThemeRenderer.animEnabled()
			? ScuffleThemeRenderer.easeOutCubic((System.currentTimeMillis() - this.openTimeMs) / 180.0f)
			: 1.0f;
		float slideY = (1.0f - prog) * 12.0f;

		gui.pose().pushMatrix();
		gui.pose().translate(0.0f, slideY);

		int cardW = 264;
		int cardH = 196;
		int cardX = this.width / 2 - cardW / 2;
		int cardY = this.height / 2 - 94;

		ScuffleThemeRenderer.drawWindowFrame(gui, cardX, cardY, cardW, cardH);

		gui.centeredText(
			this.font,
			cfg.customTitle.toUpperCase() + " PAUSE",
			this.width / 2,
			cardY + 14,
			ScuffleThemeRenderer.textPrimary()
		);
		gui.centeredText(
			this.font,
			"Skygens • Press RShift for Client Settings",
			this.width / 2,
			cardY + 27,
			ScuffleThemeRenderer.textSecondary()
		);

		super.extractRenderState(gui, mouseX, mouseY, partialTick);
		gui.pose().popMatrix();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_RSHIFT) {
			this.minecraft.setScreenAndShow(new ScuffleCustomizeScreen(this));
			return true;
		}
		return super.keyPressed(event);
	}
}
