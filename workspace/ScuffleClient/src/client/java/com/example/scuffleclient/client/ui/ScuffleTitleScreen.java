package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.example.scuffleclient.client.social.ScuffleSocialClient;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

public class ScuffleTitleScreen extends Screen {
	private long openTimeMs;

	public ScuffleTitleScreen() {
		super(Component.literal("Scuffle Client Main Menu"));
	}

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
		int cx = this.width / 2;
		int y = this.height / 2 - 58;
		int fullW = 228;
		int halfW = 111;
		int h = 22;

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y, fullW, h,
			"Play Scufflemc.net (Skygens)",
			ScuffleButton.Variant.PRIMARY,
			btn -> {
				ServerAddress addr = ServerAddress.parseString("Scufflemc.net");
				ServerData data = new ServerData("ScuffleMC Skygens", "Scufflemc.net", ServerData.Type.OTHER);
				ConnectScreen.startConnecting(this, this.minecraft, addr, data, false, null);
			}
		));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 27, halfW, h,
			"Singleplayer",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new SelectWorldScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx + 3, y + 27, halfW, h,
			"Multiplayer",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new JoinMultiplayerScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 54, fullW, h,
			"Scuffle Client Settings",
			ScuffleButton.Variant.CHIP,
			btn -> this.minecraft.setScreenAndShow(new ScuffleCustomizeScreen(this))
		).setSelected(true));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 81, halfW, h,
			"Friends & Chat",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new ScuffleFriendsScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx + 3, y + 81, halfW, h,
			"HUD Editor",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new ScuffleHudEditorScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx - fullW / 2, y + 108, halfW, h,
			"MC Options",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new OptionsScreen(this, this.minecraft.options))
		));

		this.addRenderableWidget(new ScuffleButton(
			cx + 3, y + 108, halfW, h,
			"Quit Game",
			ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.stop()
		));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
		ScuffleConfig cfg = ScuffleConfig.get();
		ScuffleThemeRenderer.drawBackdrop(gui, this.width, this.height, false);

		float prog = ScuffleThemeRenderer.animEnabled()
			? ScuffleThemeRenderer.easeOutCubic((System.currentTimeMillis() - this.openTimeMs) / 220.0f)
			: 1.0f;
		float slideY = (1.0f - prog) * 14.0f;

		gui.pose().pushMatrix();
		gui.pose().translate(0.0f, slideY);

		int cardW = 276;
		int cardH = 228;
		int cardX = this.width / 2 - cardW / 2;
		int cardY = this.height / 2 - 124;

		ScuffleThemeRenderer.drawWindowFrame(gui, cardX, cardY, cardW, cardH);

		String titleText = (cfg.customTitle != null && !cfg.customTitle.isBlank())
			? cfg.customTitle.toUpperCase()
			: "SCUFFLE CLIENT";
		gui.centeredText(this.font, titleText, this.width / 2, cardY + 14, ScuffleThemeRenderer.textPrimary());
		gui.centeredText(
			this.font,
			"SKYGENS EDITION • SCUFFLEMC.NET",
			this.width / 2,
			cardY + 26,
			ScuffleThemeRenderer.borderBright()
		);
		gui.centeredText(
			this.font,
			"Profile: " + cfg.instanceName + "  |  " + ScuffleSocialClient.get().getActiveUsername(),
			this.width / 2,
			cardY + 40,
			ScuffleThemeRenderer.textSecondary()
		);

		ScuffleSocialClient social = ScuffleSocialClient.get();
		String friendBadge = social.isConnected()
			? "Friends Online: " + social.getOnlineFriendsCount() + "  |  O: Friends  |  RShift: Settings"
			: "RShift: Scuffle Settings  |  O: Friends & Chat";
		gui.text(this.font, friendBadge, 12, this.height - 16, ScuffleThemeRenderer.textSecondary());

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

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}
}
