package com.example.scuffleclient.client.ui;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class ScuffleCustomizeScreen extends Screen {
	private enum SidebarTab {
		MODS("Mods"),
		PERFORMANCE("Performance"),
		THEMES("Themes");

		final String label;
		SidebarTab(String label) { this.label = label; }
	}

	private static final List<String> ACCENTS = List.of("#22c55e", "#4ade80", "#a855f7", "#38bdf8", "#f59e0b");
	private static final List<String> PURPLES = List.of("#a855f7", "#9333ea", "#c084fc", "#6366f1");

	private final Screen parent;
	private SidebarTab sidebarTab = SidebarTab.MODS;
	private ScuffleModRegistry.Category activeCategory = ScuffleModRegistry.Category.ALL;
	private boolean favoritesOnly = false;
	private String searchQuery = "";
	private int scrollOffset = 0;
	private int maxScroll = 0;
	private long openTimeMs;
	private EditBox searchBox;
	private final List<ScuffleModCard> modCards = new ArrayList<>();

	private int gridTop;
	private int gridBottom;
	private int gridLeft;
	private int gridWidth;
	private boolean draggingScrollbar = false;

	public ScuffleCustomizeScreen(Screen parent) {
		super(Component.literal("Scuffle Client Settings"));
		this.parent = parent;
	}

	private int winW() { return Math.min(620, this.width - 16); }
	private int winH() { return Math.min(360, this.height - 16); }
	private int winX() { return (this.width - winW()) / 2; }
	private int winY() { return (this.height - winH()) / 2; }

	@Override
	protected void init() {
		this.openTimeMs = System.currentTimeMillis();
		this.modCards.clear();

		ScuffleConfig cfg = ScuffleConfig.get();
		int wx = winX();
		int wy = winY();
		int ww = winW();
		int wh = winH();

		int sideW = 104;
		int contentX = wx + sideW + 10;
		int contentW = ww - sideW - 28;

		// Left Sidebar Navigation
		int sy = wy + 34;
		for (SidebarTab st : SidebarTab.values()) {
			this.addRenderableWidget(new ScuffleButton(
				wx + 8, sy, sideW - 16, 20, st.label, ScuffleButton.Variant.CHIP,
				btn -> {
					this.sidebarTab = st;
					this.scrollOffset = 0;
					this.rebuildWidgets();
				}
			).setSelected(this.sidebarTab == st));
			sy += 24;
		}

		this.addRenderableWidget(new ScuffleButton(
			wx + 8, sy, sideW - 16, 20, "Friends", ScuffleButton.Variant.DEFAULT,
			btn -> this.minecraft.setScreenAndShow(new ScuffleFriendsScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			wx + 8, wy + wh - 28, sideW - 16, 20, "Edit HUD layout", ScuffleButton.Variant.PRIMARY,
			btn -> this.minecraft.setScreenAndShow(new ScuffleHudEditorScreen(this))
		));

		this.addRenderableWidget(new ScuffleButton(
			wx + ww - 26, wy + 8, 18, 18, "X", ScuffleButton.Variant.DEFAULT,
			btn -> onClose()
		));

		if (sidebarTab == SidebarTab.MODS) {
			int searchW = Math.min(132, Math.max(84, contentW / 3));
			this.searchBox = new EditBox(this.font, wx + ww - searchW - 32, wy + 8, searchW, 18, Component.literal("Search modules"));
			this.searchBox.setValue(this.searchQuery);
			this.searchBox.setResponder(q -> {
				this.searchQuery = q;
				this.scrollOffset = 0;
				this.rebuildWidgets();
			});
			this.addRenderableWidget(this.searchBox);

			// Filter pills
			int px = contentX;
			int py = wy + 33;
			this.addRenderableWidget(new ScuffleButton(
				px, py, 22, 18, "★", ScuffleButton.Variant.CHIP,
				btn -> {
					this.favoritesOnly = !this.favoritesOnly;
					this.scrollOffset = 0;
					this.rebuildWidgets();
				}
			).setSelected(this.favoritesOnly));
			px += 26;

			for (ScuffleModRegistry.Category cat : ScuffleModRegistry.Category.values()) {
				int pw = this.font.width(cat.label) + 12;
				if (px + pw > wx + ww - 14) break;
				this.addRenderableWidget(new ScuffleButton(
					px, py, pw, 18, cat.label, ScuffleButton.Variant.CHIP,
					btn -> {
						this.favoritesOnly = false;
						this.activeCategory = cat;
						this.scrollOffset = 0;
						this.rebuildWidgets();
					}
				).setSelected(!this.favoritesOnly && this.activeCategory == cat));
				px += pw + 4;
			}

			// Filter modules
			List<ScuffleModRegistry.ModDef> filtered = new ArrayList<>();
			String q = searchQuery.trim().toLowerCase();
			for (ScuffleModRegistry.ModDef m : ScuffleModRegistry.MODS) {
				if (favoritesOnly && !cfg.favoriteModules.contains(m.id())) continue;
				if (!favoritesOnly && activeCategory != ScuffleModRegistry.Category.ALL && m.category() != activeCategory) continue;
				if (!q.isEmpty() && !m.name().toLowerCase().contains(q)) continue;
				filtered.add(m);
			}

			int cols = contentW >= 360 ? 4 : 3;
			int gap = 6;
			int cardW = (contentW - gap * (cols - 1)) / cols;
			int cardH = 62;
			this.gridLeft = contentX;
			this.gridWidth = contentW;
			this.gridTop = wy + 57;
			int gridVisibleH = wh - 67;
			this.gridBottom = this.gridTop + gridVisibleH;

			int totalRows = (filtered.size() + cols - 1) / cols;
			int totalH = totalRows * (cardH + gap);
			this.maxScroll = Math.max(0, totalH - gridVisibleH);
			this.scrollOffset = Math.clamp(this.scrollOffset, 0, this.maxScroll);

			for (int i = 0; i < filtered.size(); i++) {
				ScuffleModRegistry.ModDef m = filtered.get(i);
				int row = i / cols;
				int col = i % cols;
				int cx = contentX + col * (cardW + gap);
				int cy = gridTop + row * (cardH + gap) - scrollOffset;

				ScuffleModCard card = new ScuffleModCard(
					cx, cy, cardW, cardH, m,
					() -> this.minecraft.setScreenAndShow(new ScuffleModConfigScreen(this, m)),
					() -> {}
				);
				this.modCards.add(card);
				this.addWidget(card); // input routed cleanly with scissor bounds check
			}

			if (this.maxScroll > 0) {
				this.addRenderableWidget(new ScuffleButton(
					wx + ww - 16, gridTop, 10, 12, "▲", ScuffleButton.Variant.DEFAULT,
					btn -> scrollBy(-48)
				));
				this.addRenderableWidget(new ScuffleButton(
					wx + ww - 16, gridBottom - 12, 10, 12, "▼", ScuffleButton.Variant.DEFAULT,
					btn -> scrollBy(48)
				));
			}
		} else if (sidebarTab == SidebarTab.PERFORMANCE) {
			int y = wy + 44;
			int halfW = (contentW - 10) / 2;
			this.addRenderableWidget(new ScuffleToggle(contentX, y, halfW, 22, "FPS Boost", cfg.fpsBoost, v -> { cfg.fpsBoost = v; ScuffleConfig.save(); }));
			this.addRenderableWidget(new ScuffleToggle(contentX + halfW + 10, y, halfW, 22, "Fullbright", cfg.fullbright, v -> { cfg.fullbright = v; ScuffleConfig.save(); }));
			this.addRenderableWidget(new ScuffleToggle(contentX, y + 28, halfW, 22, "Low Fire View", cfg.lowFire, v -> { cfg.lowFire = v; ScuffleConfig.save(); }));
			this.addRenderableWidget(new ScuffleToggle(contentX + halfW + 10, y + 28, halfW, 22, "Low Particles", cfg.lowParticles, v -> { cfg.lowParticles = v; ScuffleConfig.save(); }));
			this.addRenderableWidget(new ScuffleToggle(contentX, y + 56, halfW, 22, "Clear Skies", cfg.clearWeather, v -> { cfg.clearWeather = v; ScuffleConfig.save(); }));
			this.addRenderableWidget(new ScuffleToggle(contentX + halfW + 10, y + 56, halfW, 22, "No Hurt Tilt", cfg.noHurtTilt, v -> { cfg.noHurtTilt = v; ScuffleConfig.save(); }));
		} else {
			int y = wy + 44;
			int halfW = (contentW - 10) / 2;
			ScuffleThemeRenderer.UiTheme[] themes = ScuffleThemeRenderer.UiTheme.values();
			for (int i = 0; i < themes.length; i++) {
				ScuffleThemeRenderer.UiTheme t = themes[i];
				int bx = (i % 2 == 0) ? contentX : contentX + halfW + 10;
				int by = y + (i / 2) * 26;
				this.addRenderableWidget(new ScuffleButton(
					bx, by, halfW, 20, "Theme: " + t.label, ScuffleButton.Variant.CHIP,
					btn -> {
						cfg.uiTheme = t.name();
						ScuffleConfig.save();
						this.rebuildWidgets();
					}
				).setSelected(ScuffleThemeRenderer.theme() == t));
			}

			this.addRenderableWidget(new ScuffleToggle(contentX, y + 58, halfW, 20, "Menu Animations", cfg.menuAnimations, v -> { cfg.menuAnimations = v; ScuffleConfig.save(); }));
			this.addRenderableWidget(new ScuffleToggle(contentX + halfW + 10, y + 58, halfW, 20, "Custom Menus", cfg.inGameCustomMenu, v -> { cfg.inGameCustomMenu = v; ScuffleConfig.save(); }));

			this.addRenderableWidget(new ScuffleButton(
				contentX, y + 86, halfW, 20, "Primary Green: " + cfg.accentColor, ScuffleButton.Variant.DEFAULT,
				btn -> {
					int idx = ACCENTS.indexOf(cfg.accentColor);
					cfg.accentColor = ACCENTS.get((idx + 1) % ACCENTS.size());
					ScuffleConfig.save();
					btn.setLabel("Primary Green: " + cfg.accentColor);
				}
			));
			this.addRenderableWidget(new ScuffleButton(
				contentX + halfW + 10, y + 86, halfW, 20, "Secondary Purple: " + cfg.secondaryColor, ScuffleButton.Variant.DEFAULT,
				btn -> {
					int idx = PURPLES.indexOf(cfg.secondaryColor);
					cfg.secondaryColor = PURPLES.get((idx + 1) % PURPLES.size());
					ScuffleConfig.save();
					btn.setLabel("Secondary Purple: " + cfg.secondaryColor);
				}
			));
		}
	}

	private void scrollBy(int delta) {
		if (maxScroll <= 0) return;
		int next = Math.clamp(this.scrollOffset + delta, 0, this.maxScroll);
		if (next != this.scrollOffset) {
			this.scrollOffset = next;
			this.rebuildWidgets();
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (sidebarTab == SidebarTab.MODS && maxScroll > 0) {
			scrollBy((int) (-verticalAmount * 28));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (sidebarTab == SidebarTab.MODS && maxScroll > 0) {
			int sbX = winX() + winW() - 16;
			if (event.x() >= sbX && event.x() <= sbX + 10 && event.y() >= gridTop + 14 && event.y() <= gridBottom - 14) {
				this.draggingScrollbar = true;
				this.setDragging(true);
				updateScrollFromMouse(event.y());
				return true;
			}
			// Ignore clicks on clipped cards outside the visible grid viewport
			if (event.x() >= gridLeft && event.x() <= gridLeft + gridWidth && (event.y() < gridTop || event.y() > gridBottom)) {
				for (ScuffleModCard c : modCards) {
					c.visible = false;
				}
				boolean res = super.mouseClicked(event, doubleClick);
				for (ScuffleModCard c : modCards) {
					c.visible = true;
				}
				return res;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingScrollbar && maxScroll > 0) {
			updateScrollFromMouse(event.y());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingScrollbar) {
			draggingScrollbar = false;
			setDragging(false);
			return true;
		}
		return super.mouseReleased(event);
	}

	private void updateScrollFromMouse(double my) {
		int trackTop = gridTop + 14;
		int trackH = Math.max(10, (gridBottom - 14) - trackTop);
		double ratio = Math.clamp((my - trackTop) / (double) trackH, 0.0, 1.0);
		int next = (int) Math.round(ratio * maxScroll);
		if (next != scrollOffset) {
			scrollOffset = next;
			rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
		ScuffleConfig cfg = ScuffleConfig.get();
		ScuffleThemeRenderer.drawBackdrop(gui, this.width, this.height, true);

		float prog = ScuffleThemeRenderer.animEnabled()
			? ScuffleThemeRenderer.easeOutCubic((System.currentTimeMillis() - this.openTimeMs) / 180.0f)
			: 1.0f;

		gui.pose().pushMatrix();
		gui.pose().translate(0.0f, (1.0f - prog) * 10.0f);

		int wx = winX();
		int wy = winY();
		int ww = winW();
		int wh = winH();
		int sideW = 104;

		ScuffleThemeRenderer.drawWindowFrame(gui, wx, wy, ww, wh);
		gui.verticalLine(wx + sideW, wy + 6, wy + wh - 6, ScuffleThemeRenderer.borderSubtle());

		gui.text(this.font, "SCUFFLE CLIENT", wx + 10, wy + 12, ScuffleThemeRenderer.borderBright(), false);
		gui.text(this.font, cfg.instanceName, wx + 10, wy + wh - 41, ScuffleThemeRenderer.textMuted(), false);

		int contentX = wx + sideW + 10;
		if (sidebarTab == SidebarTab.MODS) {
			gui.text(this.font, "Mods", contentX, wy + 10, ScuffleThemeRenderer.textPrimary(), false);
			String sub = ScuffleModRegistry.MODS.size() + " • " + ScuffleModRegistry.countEnabled(cfg) + " on";
			gui.text(this.font, sub, contentX + 34, wy + 10, ScuffleThemeRenderer.textSecondary(), false);

			// Scissor-clipped smooth Mod Grid viewport
			gui.enableScissor(gridLeft - 1, gridTop, gridLeft + gridWidth + 1, gridBottom);
			int clippedMouseY = (mouseY >= gridTop && mouseY <= gridBottom) ? mouseY : -9999;
			for (ScuffleModCard card : modCards) {
				if (card.getY() + card.getHeight() >= gridTop && card.getY() <= gridBottom) {
					card.extractRenderState(gui, mouseX, clippedMouseY, partialTick);
				}
			}
			gui.disableScissor();

			// Sleek Scrollbar Track & Thumb
			if (maxScroll > 0) {
				int sbX = wx + ww - 14;
				int trackTop = gridTop + 14;
				int trackBot = gridBottom - 14;
				int trackH = Math.max(12, trackBot - trackTop);
				gui.fill(sbX, trackTop, sbX + 6, trackBot, 0x66110D20);
				int thumbH = Math.max(18, (trackH * trackH) / (trackH + maxScroll));
				int thumbY = trackTop + (int) (((trackH - thumbH) * (double) scrollOffset) / maxScroll);
				gui.fill(sbX, thumbY, sbX + 6, thumbY + thumbH, ScuffleThemeRenderer.borderBright());
			}
		} else {
			gui.text(this.font, sidebarTab.label, contentX, wy + 12, ScuffleThemeRenderer.textPrimary(), false);
		}

		super.extractRenderState(gui, mouseX, mouseY, partialTick);
		gui.pose().popMatrix();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_RSHIFT && (searchBox == null || !searchBox.isFocused())) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		ScuffleConfig.save();
		this.minecraft.setScreenAndShow(this.parent);
	}
}
