package com.mopo.displaystudio.gui.studio;

import com.mopo.displaystudio.gui.DisplayEditorOverlayScreen;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.fabriclib.client.gui.TabbedStudioScreen;
import com.mopo.fabriclib.client.gui.ThemeCustomizerTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

public class DisplayStudioScreen extends TabbedStudioScreen {
	private final ModelsStudioTab modelsTab;
	private final BlueprintsStudioTab blueprintsTab;
	private final ExportStudioTab exportTab;
	private final ThemeCustomizerTab themeTab;

	public DisplayStudioScreen(Screen parent, String initialTabId) {
		super(parent, "Display Studio", initialTabId != null ? initialTabId : "models");
		ClientDisplayWorldManager.get().ensureLoaded();
		this.modelsTab = new ModelsStudioTab(this::rebuildWidgets, this::showStatus);
		this.blueprintsTab = new BlueprintsStudioTab(this::rebuildWidgets, this::showStatus);
		this.exportTab = new ExportStudioTab(this::rebuildWidgets, this::showStatus);
		this.themeTab = new ThemeCustomizerTab(this::rebuildWidgets, this::showStatus);
	}

	@Override
	protected List<TabEntry> collectVisibleTabs() {
		return List.of(
				new TabEntry("models", "Models", "Manage placed models", modelsTab),
				new TabEntry("blueprints", "Blueprints", "Starter & saved presets", blueprintsTab),
				new TabEntry("export", "Export", "/summon & SNBT output", exportTab),
				new TabEntry("theme", "Theme", "Customize Studio colors", themeTab)
		);
	}

	@Override
	protected int addCustomToolbarButtons(int rightEdgeX, int tbY) {
		int bw = 68;
		int bx = rightEdgeX - bw - 4;
		StudioButton editBtn = new StudioButton(bx, tbY, bw, 18, "3D Editor", StudioButton.Variant.PRIMARY, b -> {
			ClientDisplayWorldManager.get().saveNow();
			if (minecraft != null) minecraft.gui.setScreen(new DisplayEditorOverlayScreen());
		});
		editBtn.setTooltipText("Open live in-world 3D gizmo editor [K]");
		addRenderableWidget(editBtn);
		return bx;
	}

	@Override
	protected String headerBadgeLabel() {
		return "Client-Only";
	}

	@Override
	protected int headerBadgeColor() {
		return 0x38D39F;
	}

	@Override
	public void onClose() {
		ClientDisplayWorldManager.get().saveNow();
		super.onClose();
	}
}
