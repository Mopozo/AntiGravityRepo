package com.mopo.startermod.client;

import com.mopo.fabriclib.client.gui.StudioTab;
import com.mopo.fabriclib.client.gui.TabbedStudioScreen;
import com.mopo.fabriclib.client.gui.ThemeCustomizerTab;
import com.mopo.fabriclib.client.gui.widget.StudioButton;
import com.mopo.fabriclib.client.gui.widget.StudioColorPicker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

public class SampleStudioScreen extends TabbedStudioScreen {
	private final StudioTab mainTab = new StudioTab() {
		private int color = 0x5B8CFF;

		@Override
		protected void build(Font font, WidgetAdder adder) {
			adder.add(new StudioColorPicker(x, y, 160, 96, color, c -> color = c));
			adder.add(new StudioButton(x, y + 102, 160, 20, "Action", StudioButton.Variant.PRIMARY,
					b -> showStatus("Selected #" + String.format("%06X", color), false)));
		}
	};
	private final ThemeCustomizerTab themeTab = new ThemeCustomizerTab(this::rebuildWidgets, this::showStatus);

	public SampleStudioScreen(Screen parent) {
		super(parent, "Starter Mod Studio", "main");
	}

	@Override
	protected List<TabEntry> collectVisibleTabs() {
		return List.of(
				new TabEntry("main", "Main", "Controls", mainTab),
				new TabEntry("theme", "Theme", "Studio Styles", themeTab)
		);
	}
}
