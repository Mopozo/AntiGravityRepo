package com.mopo.displaystudio.gui;

import com.mopo.displaystudio.gizmo.GizmoController;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayPart;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class DisplayEditorHud implements HudElement {
	@Override
	public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || mc.gui.screen() != null) return;

		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		if (!mgr.isGizmosVisibleInWorld()) return;

		DisplayModel model = mgr.getSelectedModel();
		if (model == null) return;
		if (!mgr.shouldShowInWorld(model, ClientDisplayWorldManager.currentWorldKey(mc))) return;

		DisplayPart part = mgr.getSelectedPart();
		GizmoController ctrl = GizmoController.get();
		Font font = mc.font;

		String partLabel = part != null ? (" / " + part.name) : "";
		String line1 = model.name + partLabel + "  •  " + ctrl.getMode().label + " • " + ctrl.getSpace().label
				+ (ctrl.isSnapEnabled() ? " • Snap" : "");
		String line2 = "[K] 3D Editor   [J] Gizmos   [O] Studio Hub";

		int w = Math.max(font.width(line1), font.width(line2)) + 18;
		int h = 28;
		int x = (mc.getWindow().getGuiScaledWidth() - w) / 2;
		int y = 6;

		StudioThemeRenderer.drawPanel(g, x, y, w, h,
				StudioThemeRenderer.argb(205, StudioThemeRenderer.windowBg() & 0xFFFFFF),
				StudioThemeRenderer.borderSubtle());
		g.centeredText(font, line1, x + w / 2, y + 5, StudioThemeRenderer.textPrimary());
		g.centeredText(font, line2, x + w / 2, y + 16, StudioThemeRenderer.textMuted());
	}
}
