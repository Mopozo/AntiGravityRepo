package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class ScuffleModConfigScreen extends Screen {
	private static final List<String> CROSSHAIR_STYLES = List.of("cross", "dot", "t_shape", "box");
	private static final List<String> CROSSHAIR_COLORS = List.of("#22c55e", "#a855f7", "#ffffff", "#38bdf8", "#facc15");

	private final Screen parent;
	private final ScuffleModRegistry.ModDef mod;
	private long openTimeMs;
	private EditBox autoGgBox;

	public ScuffleModConfigScreen(Screen parent, ScuffleModRegistry.ModDef mod) {
		super(Component.literal(mod.name() + " Settings"));
		this.parent = parent;
		this.mod = mod;
	}

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
		ScuffleConfig cfg = ScuffleConfig.get();

		int cx = this.width / 2;
		int cardW = 360;
		int cardX = cx - cardW / 2;
		int cardY = Math.max(24, this.height / 2 - 122);
		int leftX = cardX + 18;
		int rightX = cx + 6;
		int colW = 158;
		int y = cardY + 58;

		// Master Enabled + Favorite toggles
		this.addRenderableWidget(new ScuffleToggle(
			leftX, y, colW, 20, "Enabled", mod.isEnabled(cfg),
			v -> mod.setEnabled(cfg, v)
		));

		boolean fav = cfg.favoriteModules.contains(mod.id());
		this.addRenderableWidget(new ScuffleToggle(
			rightX, y, colW, 20, "Favorite", fav,
			v -> {
				if (v) cfg.favoriteModules.add(mod.id());
				else cfg.favoriteModules.remove(mod.id());
				ScuffleConfig.save();
			}
		));

		int sy = y + 32;
		switch (mod.id()) {
			case "low_health" -> {
				this.addRenderableWidget(new ScuffleButton(
					leftX, sy, colW, 20,
					"Threshold: " + cfg.lowHealthThreshold + " HP",
					ScuffleButton.Variant.DEFAULT,
					btn -> {
						cfg.lowHealthThreshold = cfg.lowHealthThreshold >= 14 ? 2 : cfg.lowHealthThreshold + 2;
						ScuffleConfig.save();
						btn.setLabel("Threshold: " + cfg.lowHealthThreshold + " HP");
					}
				));
				this.addRenderableWidget(new ScuffleToggle(
					rightX, sy, colW, 20, "Red/Purple Vignette", cfg.lowHealthVignette,
					v -> {
						cfg.lowHealthVignette = v;
						ScuffleConfig.save();
					}
				));
			}
			case "armor_break" -> this.addRenderableWidget(new ScuffleButton(
				leftX, sy, colW * 2 + 12, 20,
				"Warn Below Durability: " + cfg.armorBreakPercent + "%",
				ScuffleButton.Variant.DEFAULT,
				btn -> {
					cfg.armorBreakPercent = cfg.armorBreakPercent >= 50 ? 10 : cfg.armorBreakPercent + 5;
					ScuffleConfig.save();
					btn.setLabel("Warn Below Durability: " + cfg.armorBreakPercent + "%");
				}
			));
			case "zoom" -> this.addRenderableWidget(new ScuffleButton(
				leftX, sy, colW * 2 + 12, 20,
				"Zoom FOV (Hold C): " + cfg.zoomFov,
				ScuffleButton.Variant.DEFAULT,
				btn -> {
					cfg.zoomFov = cfg.zoomFov <= 20 ? 60 : cfg.zoomFov - 10;
					ScuffleConfig.save();
					btn.setLabel("Zoom FOV (Hold C): " + cfg.zoomFov);
				}
			));
			case "auto_gg" -> {
				this.autoGgBox = new EditBox(this.font, leftX, sy, colW * 2 + 12, 20, Component.literal("Auto GG Message"));
				this.autoGgBox.setMaxLength(64);
				this.autoGgBox.setValue(cfg.autoGgMessage == null ? "gg" : cfg.autoGgMessage);
				this.autoGgBox.setResponder(txt -> {
					cfg.autoGgMessage = txt;
					ScuffleConfig.save();
				});
				this.addRenderableWidget(this.autoGgBox);
			}
			case "custom_crosshair" -> {
				this.addRenderableWidget(new ScuffleButton(
					leftX, sy, colW, 20, "Style: " + cfg.crosshairStyle, ScuffleButton.Variant.DEFAULT,
					btn -> {
						int idx = CROSSHAIR_STYLES.indexOf(cfg.crosshairStyle);
						cfg.crosshairStyle = CROSSHAIR_STYLES.get((idx + 1) % CROSSHAIR_STYLES.size());
						ScuffleConfig.save();
						btn.setLabel("Style: " + cfg.crosshairStyle);
					}
				));
				this.addRenderableWidget(new ScuffleButton(
					rightX, sy, colW, 20, "Color: " + cfg.crosshairColor, ScuffleButton.Variant.DEFAULT,
					btn -> {
						int idx = CROSSHAIR_COLORS.indexOf(cfg.crosshairColor);
						cfg.crosshairColor = CROSSHAIR_COLORS.get((idx + 1) % CROSSHAIR_COLORS.size());
						ScuffleConfig.save();
						btn.setLabel("Color: " + cfg.crosshairColor);
					}
				));
				this.addRenderableWidget(new ScuffleButton(
					leftX, sy + 26, colW, 20, "Size: " + cfg.crosshairSize + "px (+)", ScuffleButton.Variant.DEFAULT,
					btn -> {
						cfg.crosshairSize = cfg.crosshairSize >= 14 ? 3 : cfg.crosshairSize + 1;
						ScuffleConfig.save();
						btn.setLabel("Size: " + cfg.crosshairSize + "px (+)");
					}
				));
				this.addRenderableWidget(new ScuffleButton(
					rightX, sy + 26, colW, 20, "Gap: " + cfg.crosshairGap + "px (+)", ScuffleButton.Variant.DEFAULT,
					btn -> {
						cfg.crosshairGap = cfg.crosshairGap >= 8 ? 0 : cfg.crosshairGap + 1;
						ScuffleConfig.save();
						btn.setLabel("Gap: " + cfg.crosshairGap + "px (+)");
					}
				));
				this.addRenderableWidget(new ScuffleButton(
					leftX, sy + 52, colW, 20, "Thickness: " + cfg.crosshairThickness + "px (+)", ScuffleButton.Variant.DEFAULT,
					btn -> {
						cfg.crosshairThickness = cfg.crosshairThickness >= 4 ? 1 : cfg.crosshairThickness + 1;
						ScuffleConfig.save();
						btn.setLabel("Thickness: " + cfg.crosshairThickness + "px (+)");
					}
				));
			}
			default -> {
				// HUD / General module controls: Master HUD toggle + HUD Editor shortcut
				this.addRenderableWidget(new ScuffleToggle(
					leftX, sy, colW, 20, "Master HUD", cfg.inGameHudEnabled,
					v -> {
						cfg.inGameHudEnabled = v;
						ScuffleConfig.save();
					}
				));
				this.addRenderableWidget(new ScuffleButton(
					rightX, sy, colW, 20, "Open HUD Editor", ScuffleButton.Variant.CHIP,
					btn -> this.minecraft.setScreenAndShow(new ScuffleHudEditorScreen(this))
				));
			}
		}

		// Bottom buttons: Open HUD Editor + Back to Mods
		int bottomY = cardY + 206;
		this.addRenderableWidget(new ScuffleButton(
			leftX, bottomY, colW, 21, "Edit HUD Layout", ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new ScuffleHudEditorScreen(this))
		));
		this.addRenderableWidget(new ScuffleButton(
			rightX, bottomY, colW, 21, "Save & Back", ScuffleButton.Variant.PRIMARY,
			btn -> onClose()
		));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
		ScuffleThemeRenderer.drawBackdrop(gui, this.width, this.height, true);

		float prog = ScuffleThemeRenderer.animEnabled()
			? ScuffleThemeRenderer.easeOutCubic((System.currentTimeMillis() - this.openTimeMs) / 160.0f)
			: 1.0f;
		gui.pose().pushMatrix();
		gui.pose().translate(0.0f, (1.0f - prog) * 10.0f);

		int cx = this.width / 2;
		int cardW = 360;
		int cardH = 240;
		int cardX = cx - cardW / 2;
		int cardY = Math.max(24, this.height / 2 - 122);

		ScuffleThemeRenderer.drawWindowFrame(gui, cardX, cardY, cardW, cardH);

		gui.centeredText(
			this.font,
			mod.name().toUpperCase() + " SETTINGS",
			cx,
			cardY + 12,
			ScuffleThemeRenderer.textPrimary()
		);
		gui.centeredText(
			this.font,
			mod.category().label + " Module  •  " + mod.description(),
			cx,
			cardY + 26,
			ScuffleThemeRenderer.textSecondary()
		);
		ScuffleThemeRenderer.drawSectionHeader(
			gui, this.font, "Module Configuration", cardX + 18, cardY + 42, cardW - 36
		);

		super.extractRenderState(gui, mouseX, mouseY, partialTick);
		gui.pose().popMatrix();
	}

	@Override
	public void onClose() {
		ScuffleConfig.save();
		this.minecraft.setScreenAndShow(this.parent);
	}
}
