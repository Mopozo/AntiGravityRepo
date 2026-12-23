package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class ScuffleModCard extends AbstractWidget {
	private final ScuffleModRegistry.ModDef mod;
	private final Runnable onOpenSettings;
	private final Runnable onStateChanged;
	private float hoverAnim = 0.0f;
	private long lastFrameMs = 0L;

	public ScuffleModCard(
		int x,
		int y,
		int width,
		int height,
		ScuffleModRegistry.ModDef mod,
		Runnable onOpenSettings,
		Runnable onStateChanged
	) {
		super(x, y, width, height, Component.literal(mod.name()));
		this.mod = mod;
		this.onOpenSettings = onOpenSettings;
		this.onStateChanged = onStateChanged;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		ScuffleConfig cfg = ScuffleConfig.get();
		boolean enabled = mod.isEnabled(cfg);
		boolean favorited = cfg.favoriteModules.contains(mod.id());
		boolean hovered = isHovered();

		long now = System.currentTimeMillis();
		float dt = lastFrameMs == 0L ? 0.016f : Math.clamp((now - lastFrameMs) / 1000.0f, 0.001f, 0.08f);
		lastFrameMs = now;
		if (ScuffleThemeRenderer.animEnabled()) {
			hoverAnim += ((hovered ? 1.0f : 0.0f) - hoverAnim) * Math.min(1.0f, dt * 14.0f);
		} else {
			hoverAnim = hovered ? 1.0f : 0.0f;
		}

		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		int cardBg = ScuffleThemeRenderer.lerpArgb(
			ScuffleThemeRenderer.panelBg(),
			ScuffleThemeRenderer.buttonHoverBg(),
			hoverAnim * 0.45f
		);
		int border = enabled
			? ScuffleThemeRenderer.lerpArgb(ScuffleThemeRenderer.borderBright(), 0xFFFFFFFF, hoverAnim * 0.25f)
			: ScuffleThemeRenderer.lerpArgb(ScuffleThemeRenderer.borderSubtle(), ScuffleThemeRenderer.purpleAccent(), hoverAnim);

		g.fill(x, y, x + w, y + h, cardBg);
		g.outline(x, y, w, h, border);
		if (enabled) {
			ScuffleThemeRenderer.drawGradientBar(
				g, x + 1, y + 1, w - 2, 2,
				ScuffleThemeRenderer.purpleAccent(),
				ScuffleThemeRenderer.greenAccent()
			);
		}
		if (hovered) {
			ScuffleThemeRenderer.drawHoverSweep(g, x, y, w, h, hoverAnim * 0.7f);
		}

		Font font = Minecraft.getInstance().font;

		// Top-left Favorite Star (always visible if favorited or card hovered)
		if (favorited || hovered) {
			boolean starHot = hovered && mouseX >= x + 3 && mouseX <= x + 17 && mouseY >= y + 3 && mouseY <= y + 17;
			int starCol = favorited ? 0xFFFACC15 : (starHot ? 0xFFFFFFFF : ScuffleThemeRenderer.textMuted());
			g.text(font, "★", x + 6, y + 5, starCol, false);
		}

		// Top-right Gear Icon (opens separate Mod Customization screen)
		boolean gearHot = hovered && mouseX >= x + w - 18 && mouseX <= x + w - 2 && mouseY >= y + 3 && mouseY <= y + 18;
		int gearCol = gearHot ? ScuffleThemeRenderer.borderBright() : ScuffleThemeRenderer.textSecondary();
		if (hovered || gearHot) {
			g.text(font, "⚙", x + w - 14, y + 5, gearCol, false);
		}

		// Center Icon Badge + Title
		int iconCol = enabled ? ScuffleThemeRenderer.borderBright() : ScuffleThemeRenderer.textSecondary();
		g.centeredText(font, mod.icon(), x + w / 2, y + 14, iconCol);
		g.centeredText(font, mod.name(), x + w / 2, y + 29, ScuffleThemeRenderer.textPrimary());

		// Bottom Full-Width ENABLED / DISABLED Bar (matches Kite Client reference)
		int bx = x + 6;
		int by = y + h - 20;
		int bw = w - 12;
		int bh = 14;
		ScuffleThemeRenderer.drawButtonFrame(g, bx, by, bw, bh, enabled, enabled, true, hoverAnim, 0.0f);
		int pillTextCol = enabled && ScuffleThemeRenderer.theme() != ScuffleThemeRenderer.UiTheme.ROYAL_NAVY
			? 0xFF041409
			: (enabled ? ScuffleThemeRenderer.textPrimary() : ScuffleThemeRenderer.textSecondary());
		g.centeredText(font, enabled ? "ENABLED" : "DISABLED", x + w / 2, by + 3, pillTextCol);
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int x = getX();
		int y = getY();
		int w = getWidth();

		ScuffleConfig cfg = ScuffleConfig.get();

		// Top-left Star click -> toggle favorite
		if (mx >= x + 2 && mx <= x + 18 && my >= y + 2 && my <= y + 18) {
			if (cfg.favoriteModules.contains(mod.id())) {
				cfg.favoriteModules.remove(mod.id());
			} else {
				cfg.favoriteModules.add(mod.id());
			}
			ScuffleConfig.save();
			if (onStateChanged != null) onStateChanged.run();
			return;
		}

		// Top-right Gear click -> open dedicated customization screen
		if (mx >= x + w - 19 && mx <= x + w - 2 && my >= y + 2 && my <= y + 19) {
			if (onOpenSettings != null) onOpenSettings.run();
			return;
		}

		// Otherwise toggle module ON/OFF
		mod.setEnabled(cfg, !mod.isEnabled(cfg));
		if (onStateChanged != null) onStateChanged.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
