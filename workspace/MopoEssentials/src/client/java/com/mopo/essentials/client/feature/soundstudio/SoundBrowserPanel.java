package com.mopo.essentials.client.feature.soundstudio;

import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundClip;
import com.mopo.essentials.client.feature.soundstudio.SoundStudioModels.SoundTrackLane;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Searchable, categorized browser for every registered Minecraft sound event.
 * Left-click previews and starts drag-and-drop onto the timeline; clicking {@code +} adds
 * at the playhead; right-click opens a Vault-style context menu.
 */
public final class SoundBrowserPanel {
	public static final String[] CATEGORIES = {"All", "note", "block", "entity", "ui", "item", "ambient", "music"};
	private static final int ROW_H = 16;

	@FunctionalInterface
	public interface SoundRightClickListener {
		void onRightClick(Identifier id, double mx, double my);
	}

	private final SoundStudioState state;
	private final Runnable onClipAdded;
	private final SoundRightClickListener onSoundRightClick;

	private List<Identifier> allSounds = List.of();
	private final List<Identifier> filtered = new ArrayList<>();
	private String lastFilterKey = "";
	private int x, y, w, h;

	public SoundBrowserPanel(SoundStudioState state, Runnable onClipAdded, SoundRightClickListener onSoundRightClick) {
		this.state = state;
		this.onClipAdded = onClipAdded;
		this.onSoundRightClick = onSoundRightClick;
	}

	public void refreshCatalog() {
		List<Identifier> list = new ArrayList<>(Minecraft.getInstance().getSoundManager().getAvailableSounds());
		Collections.sort(list, (a, b) -> a.toString().compareToIgnoreCase(b.toString()));
		allSounds = list;
		lastFilterKey = "";
		rebuildFilter();
	}

	public void setBounds(int x, int y, int w, int h) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}

	private void rebuildFilter() {
		String key = state.browserCategory + "|" + state.browserSearch.trim().toLowerCase(Locale.ROOT);
		if (key.equals(lastFilterKey)) return;
		lastFilterKey = key;
		String q = state.browserSearch.trim().toLowerCase(Locale.ROOT);
		String cat = state.browserCategory;
		filtered.clear();
		for (Identifier id : allSounds) {
			String s = id.toString().toLowerCase(Locale.ROOT);
			if (!"All".equals(cat) && !id.getPath().toLowerCase(Locale.ROOT).startsWith(cat + ".")) {
				continue;
			}
			if (!q.isEmpty() && !s.contains(q)) {
				continue;
			}
			filtered.add(id);
		}
		state.browserScroll = Math.clamp(state.browserScroll, 0, Math.max(0, filtered.size() - 1));
	}

	public void render(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		if (allSounds.isEmpty()) refreshCatalog();
		rebuildFilter();
		StudioThemeConfig cfg = StudioThemeConfig.get();
		int textCol = StudioThemeRenderer.textPrimary();
		int muted = StudioThemeRenderer.textMuted();
		int accent = cfg.getAccentArgb(0.0f, 0xFF);

		StudioThemeRenderer.drawPanel(g, x, y, w, h, cfg.getPanelBgArgb(), 0x44FFFFFF);
		g.text(font, "Sounds (" + filtered.size() + ")", x + 5, y + 4, muted, false);

		int listY = y + 15;
		int listH = h - 17;
		int visible = Math.max(1, listH / ROW_H);
		g.enableScissor(x + 1, listY, x + w - 1, y + h - 1);
		for (int i = 0; i < visible; i++) {
			int idx = state.browserScroll + i;
			if (idx >= filtered.size()) break;
			Identifier id = filtered.get(idx);
			int ry = listY + i * ROW_H;
			boolean isDragSource = state.browserDragActive && id.equals(state.draggingBrowserSound);
			boolean hover = mouseX >= x + 2 && mouseX < x + w - 2 && mouseY >= ry && mouseY < ry + ROW_H;
			if (isDragSource) {
				g.fill(x + 2, ry, x + w - 2, ry + ROW_H - 1, (accent & 0x00FFFFFF) | 0x44000000);
			} else if (hover) {
				g.fill(x + 2, ry, x + w - 2, ry + ROW_H - 1, 0x33FFFFFF);
			}
			String shortPath = id.getPath();
			int maxChars = Math.max(8, (w - 26) / 6);
			if (shortPath.length() > maxChars) {
				shortPath = shortPath.substring(shortPath.length() - maxChars);
			}
			g.text(font, shortPath, x + 5, ry + 4, hover || isDragSource ? 0xFFFFFFFF : textCol, false);

			// '+' Add button
			int addX = x + w - 18;
			boolean addHover = hover && mouseX >= addX;
			g.fill(addX, ry + 2, addX + 14, ry + ROW_H - 3, addHover ? accent : 0x55303645);
			g.text(font, "+", addX + 4, ry + 4, addHover ? 0xFF101218 : 0xFFFFFFFF, false);
		}
		g.disableScissor();
	}

	public boolean mouseClicked(double mx, double my, int button) {
		if (mx < x || mx > x + w || my < y + 15 || my > y + h) return false;
		int row = (int) ((my - (y + 15)) / ROW_H);
		int idx = state.browserScroll + row;
		if (idx < 0 || idx >= filtered.size()) return false;
		Identifier id = filtered.get(idx);

		if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (onSoundRightClick != null) {
				onSoundRightClick.onRightClick(id, mx, my);
			}
			return true;
		}

		if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;

		int addX = x + w - 18;
		if (mx >= addX) {
			addSoundClipAtPlayhead(id);
			return true;
		}
		SoundStudioAudioEngine.previewSound(id, 1.0f, 1.0f);
		state.draggingBrowserSound = id;
		state.browserDragStartX = mx;
		state.browserDragStartY = my;
		state.browserDragCurX = mx;
		state.browserDragCurY = my;
		state.browserDragActive = false;
		return true;
	}

	public boolean mouseScrolled(double mx, double my, double scrollY) {
		if (mx < x || mx > x + w || my < y || my > y + h) return false;
		int max = Math.max(0, filtered.size() - 5);
		state.browserScroll = Math.clamp(state.browserScroll - (int) Math.signum(scrollY) * 2, 0, max);
		return true;
	}

	public void addSoundClipAtPlayhead(Identifier id) {
		if (state.project.tracks.isEmpty()) {
			state.project.tracks.add(new SoundTrackLane("Track 1", SoundStudioModels.TRACK_PALETTE[0]));
		}
		int tIdx = Math.clamp(state.selectedTrackIndex, 0, state.project.tracks.size() - 1);
		SoundTrackLane lane = state.project.tracks.get(tIdx);
		float dur = SoundDurationCache.getDurationSec(id);
		double start = state.snap(SoundStudioAudioEngine.getPlayheadSec());
		SoundClip clip = new SoundClip(id.toString(), tIdx, start, dur, lane.colorRgb);
		state.project.clips.add(clip);
		state.selectedClipId = clip.id;
		SoundStudioAudioEngine.previewSound(id, 1.0f, 1.0f);
		onClipAdded.run();
	}
}
