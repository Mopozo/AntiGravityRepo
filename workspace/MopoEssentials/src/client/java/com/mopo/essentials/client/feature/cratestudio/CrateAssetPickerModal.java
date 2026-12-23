package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.AnimationSummary;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.EffectSummary;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelSummary;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioTab.WidgetAdder;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioListWidget;
import com.mopo.fabriclib.client.gui.widget.StudioTextBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Reusable searchable asset picker modal (Models / Effects / Animations) with
 * inline + New, Clone, Delete, and Apply actions. Uses a non-interactive
 * BackdropWidget so the modal panel always renders cleanly beneath its widgets
 * and never gets covered by TabbedStudioScreen's renderOverlay pass.
 */
public final class CrateAssetPickerModal {
	public enum Kind {
		MODEL("Select Model"),
		EFFECT("Select Effect"),
		ANIMATION("Select Animation");

		public final String title;

		Kind(String title) {
			this.title = title;
		}
	}

	public static final class BackdropWidget extends AbstractWidget {
		private final int dimX, dimY, dimW, dimH;
		private final String title;
		private final String subtitle;

		public BackdropWidget(int dimX, int dimY, int dimW, int dimH,
							  int panelX, int panelY, int panelW, int panelH,
							  String title, String subtitle) {
			super(panelX, panelY, panelW, panelH, Component.literal(title));
			this.dimX = dimX;
			this.dimY = dimY;
			this.dimW = dimW;
			this.dimH = dimH;
			this.title = title;
			this.subtitle = subtitle == null ? "" : subtitle;
			this.active = false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
			g.fill(dimX, dimY, dimX + dimW, dimY + dimH, 0x99000000);
			int bg = 0xF5000000 | (StudioThemeConfig.get().getPanelBgArgb() & 0x00FFFFFF);
			StudioThemeRenderer.drawPanel(g, getX(), getY(), getWidth(), getHeight(), bg, StudioThemeRenderer.borderSubtle());
			Font font = net.minecraft.client.Minecraft.getInstance().font;
			g.text(font, title, getX() + 10, getY() + 8, StudioThemeRenderer.textPrimary(), false);
			if (!subtitle.isEmpty()) {
				int sw = font.width(subtitle);
				g.text(font, subtitle, getX() + getWidth() - sw - 34, getY() + 8, StudioThemeRenderer.textMuted(), false);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput narration) {
		}
	}

	public record Callbacks(
			Consumer<String> onSelect,
			Runnable onNew,
			Consumer<String> onClone,
			Consumer<String> onDelete,
			Runnable onClose
	) {
	}

	private Kind kind;
	private String title;
	private String currentId;
	private String searchQuery = "";
	private String selectedId = null;
	private Callbacks callbacks;
	private StudioListWidget<String> listWidget;

	public boolean isOpen() {
		return kind != null;
	}

	public Kind kind() {
		return kind;
	}

	public void open(Kind kind, String customTitle, String currentId, Callbacks callbacks) {
		this.kind = kind;
		this.title = (customTitle == null || customTitle.isBlank()) ? kind.title : customTitle;
		this.currentId = currentId == null ? "" : currentId;
		this.selectedId = this.currentId.isBlank() ? null : this.currentId;
		this.searchQuery = "";
		this.callbacks = callbacks;
	}

	public void close() {
		this.kind = null;
		this.callbacks = null;
		this.listWidget = null;
	}

	public void build(Font font, WidgetAdder adder, int areaX, int areaY, int areaW, int areaH,
					  CrateStudioState state, List<StudioTextBox> textBoxes) {
		if (!isOpen()) return;

		int modalW = Math.min(360, areaW - 24);
		int modalH = Math.min(268, areaH - 20);
		int modalX = areaX + (areaW - modalW) / 2;
		int modalY = areaY + (areaH - modalH) / 2;

		String subtitle = currentId.isBlank() ? "" : ("Current: " + currentId);
		adder.add(new BackdropWidget(areaX, areaY, areaW, areaH, modalX, modalY, modalW, modalH, title, subtitle));

		adder.add(new StudioButton(modalX + modalW - 26, modalY + 5, 20, 16, "X", StudioButton.Variant.DANGER, b -> {
			Runnable onClose = callbacks != null ? callbacks.onClose() : null;
			close();
			if (onClose != null) onClose.run();
		}));

		StudioTextBox searchBox = new StudioTextBox(font, modalX + 8, modalY + 25, modalW - 16, 17, "Search by id or name...");
		searchBox.setValue(searchQuery);
		searchBox.setResponder(v -> {
			searchQuery = v == null ? "" : v;
			populateList(state);
		});
		if (textBoxes != null) textBoxes.add(searchBox);
		adder.add(searchBox);

		int listY = modalY + 46;
		int listH = Math.max(60, modalH - 76);
		listWidget = new StudioListWidget<>(modalX + 8, listY, modalW - 16, listH, 24, en -> {
			if (en != null && en.data() != null) {
				selectedId = en.data();
				populateList(state);
			}
		});
		populateList(state);
		adder.add(listWidget);

		int by = modalY + modalH - 24;
		int bx = modalX + 8;
		adder.add(new StudioButton(bx, by, 54, 18, "+ New", StudioButton.Variant.DEFAULT, b -> {
			Runnable onNew = callbacks != null ? callbacks.onNew() : null;
			close();
			if (onNew != null) onNew.run();
		}));
		bx += 58;
		adder.add(new StudioButton(bx, by, 52, 18, "Clone", StudioButton.Variant.DEFAULT, b -> {
			String target = (selectedId != null && !selectedId.isBlank()) ? selectedId : currentId;
			if (target == null || target.isBlank()) return;
			Consumer<String> onClone = callbacks != null ? callbacks.onClone() : null;
			close();
			if (onClone != null) onClone.accept(target);
		}));
		bx += 56;
		adder.add(new StudioButton(bx, by, 52, 18, "Delete", StudioButton.Variant.DANGER, b -> {
			String target = (selectedId != null && !selectedId.isBlank()) ? selectedId : currentId;
			if (target == null || target.isBlank()) return;
			Consumer<String> onDelete = callbacks != null ? callbacks.onDelete() : null;
			if (onDelete != null) onDelete.accept(target);
			populateList(state);
		}));

		adder.add(new StudioButton(modalX + modalW - 96, by, 88, 18, "Use Selected", StudioButton.Variant.PRIMARY, b -> {
			String target = (selectedId != null && !selectedId.isBlank()) ? selectedId : currentId;
			if (target == null || target.isBlank()) return;
			Consumer<String> onSelect = callbacks != null ? callbacks.onSelect() : null;
			close();
			if (onSelect != null) onSelect.accept(target);
		}));
	}

	private void populateList(CrateStudioState state) {
		if (listWidget == null || kind == null) return;
		String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
		int accent = StudioThemeConfig.get().getAccentRgb(0.5f);
		List<StudioListWidget.Entry<String>> entries = new ArrayList<>();

		switch (kind) {
			case MODEL -> {
				for (ModelSummary s : state.modelSummaries) {
					if (!q.isEmpty() && !s.id().toLowerCase(Locale.ROOT).contains(q)
							&& !s.name().toLowerCase(Locale.ROOT).contains(q)) continue;
					String k = CrateStudioState.key(s.id());
					boolean isSel = selectedId != null && keyEquals(selectedId, s.id());
					boolean isAssigned = state.selectedCrate != null && keyEquals(state.selectedCrate.modelId, s.id());
					String sec = s.partsCount() + " part" + (s.partsCount() == 1 ? "" : "s")
							+ (s.baseBlockEnabled() ? "  •  Block: " + s.baseBlockMaterial() : "")
							+ (isAssigned ? "  •  [Crate]" : "")
							+ (state.dirtyModels.contains(k) ? "  •  [Unsaved]" : "");
					entries.add(new StudioListWidget.Entry<>(s.id(), Component.literal(s.id()), sec, accent, isSel));
				}
			}
			case EFFECT -> {
				for (EffectSummary s : state.effectSummaries) {
					if (!q.isEmpty() && !s.id().toLowerCase(Locale.ROOT).contains(q)
							&& !s.name().toLowerCase(Locale.ROOT).contains(q)) continue;
					String k = CrateStudioState.key(s.id());
					boolean isSel = selectedId != null && keyEquals(selectedId, s.id());
					String slotTag = "";
					if (state.selectedCrate != null) {
						if (keyEquals(state.selectedCrate.idleEffectId, s.id())) slotTag += " [Idle]";
						if (keyEquals(state.selectedCrate.openEffectId, s.id())) slotTag += " [Open]";
						if (keyEquals(state.selectedCrate.winEffectId, s.id())) slotTag += " [Win]";
					}
					String sec = s.layersCount() + " layer" + (s.layersCount() == 1 ? "" : "s")
							+ (slotTag.isEmpty() ? "" : "  • " + slotTag)
							+ (state.dirtyEffects.contains(k) ? "  •  [Unsaved]" : "");
					entries.add(new StudioListWidget.Entry<>(s.id(), Component.literal(s.id()), sec, accent, isSel));
				}
			}
			case ANIMATION -> {
				for (AnimationSummary s : state.animationSummaries) {
					if (!q.isEmpty() && !s.id().toLowerCase(Locale.ROOT).contains(q)
							&& !s.name().toLowerCase(Locale.ROOT).contains(q)) continue;
					String k = CrateStudioState.key(s.id());
					boolean isSel = selectedId != null && keyEquals(selectedId, s.id());
					boolean isAssigned = state.selectedCrate != null && keyEquals(state.selectedCrate.animationId, s.id());
					String sec = s.durationTicks() + "t  •  " + s.style()
							+ (isAssigned ? "  •  [Crate]" : "")
							+ (state.dirtyAnimations.contains(k) ? "  •  [Unsaved]" : "");
					entries.add(new StudioListWidget.Entry<>(s.id(), Component.literal(s.id()), sec, accent, isSel));
				}
			}
		}
		listWidget.setEntries(entries);
	}

	private static boolean keyEquals(String a, String b) {
		return CrateStudioState.key(a).equals(CrateStudioState.key(b));
	}
}
