package com.mopo.displaystudio.gizmo;

import com.mopo.displaystudio.gui.DisplayEditorOverlayScreen;
import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayPart;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.displaystudio.world.SelectionScope;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GizmoWorldRenderer {
	private static final int COL_X = 0xFFFF4D5A;
	private static final int COL_Y = 0xFF38E27D;
	private static final int COL_Z = 0xFF4D9DFF;
	private static final int COL_HIGHLIGHT = 0xFFFFE066;
	private static final int COL_BOX_SELECTED = 0xFF38BDF8;
	private static final int COL_BOX_OTHER = 0x664FC3F7;
	private static final int COL_MODEL_BOX = 0xAAFFFFFF;
	private static final int COL_LINK = 0x8838BDF8;

	private GizmoWorldRenderer() {
	}

	public static void onCollectSubmits(LevelRenderContext ctx) {
		if (ctx == null || ctx.levelState() == null) return;
		CameraRenderState cam = ctx.levelState().cameraRenderState;
		GizmoMath.updateCamera(cam);
		if (cam == null) return;

		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) return;

		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		boolean overlayOpen = mc.gui.screen() instanceof DisplayEditorOverlayScreen;
		if (!overlayOpen && !mgr.isGizmosVisibleInWorld()) return;

		DisplayModel selected = mgr.getSelectedModel();
		if (selected == null) return;
		if (!mgr.shouldShowInWorld(selected, ClientDisplayWorldManager.currentWorldKey(mc))) return;

		DisplayPart selectedPart = mgr.getSelectedPart();
		SelectionScope scope = mgr.getSelectionScope();
		GizmoController ctrl = GizmoController.get();

		DrawableGizmoPrimitives depthPrims = new DrawableGizmoPrimitives();
		DrawableGizmoPrimitives overlayPrims = new DrawableGizmoPrimitives();

		// Draw root anchor cross + subtle part boxes
		Vec3 root = new Vec3(selected.x, selected.y, selected.z);
		double cross = 0.16;
		depthPrims.addLine(root.add(-cross, 0, 0), root.add(cross, 0, 0), COL_MODEL_BOX, 2.0f);
		depthPrims.addLine(root.add(0, -cross, 0), root.add(0, cross, 0), COL_MODEL_BOX, 2.0f);
		depthPrims.addLine(root.add(0, 0, -cross), root.add(0, 0, cross), COL_MODEL_BOX, 2.0f);

		for (DisplayPart p : selected.parts) {
			if (!p.visible) continue;
			AABB b = selected.computePartWorldBounds(p);
			boolean isSel = selectedPart != null && (
					(scope == SelectionScope.PART && p.id.equals(selectedPart.id))
							|| (scope == SelectionScope.GROUP && !selectedPart.group.isBlank() && selectedPart.group.equalsIgnoreCase(p.group))
							|| scope == SelectionScope.MODEL
			);
			if (isSel) {
				addWireBox(overlayPrims, b, COL_BOX_SELECTED, 2.0f);
				Vec3 c = selected.computePartWorldPos(p);
				if (c.distanceToSqr(root) > 0.01) {
					depthPrims.addLine(root, c, COL_LINK, 1.5f);
				}
			} else {
				addWireBox(depthPrims, b, COL_BOX_OTHER, 1.0f);
			}
		}

		if (scope == SelectionScope.MODEL) {
			addWireBox(overlayPrims, selected.computeModelWorldBounds().inflate(0.04), COL_MODEL_BOX, 1.8f);
		}

		// Render interactive 3D gizmo
		Vec3 origin = ctrl.getGizmoOrigin(selected, selectedPart, scope);
		if (origin != null) {
			Vec3[] basis = ctrl.getGizmoBasis(selected, selectedPart, scope);
			double r = ctrl.getGizmoRadius(origin);
			GizmoHandle hi = ctrl.isDragging() ? ctrl.getActiveHandle() : ctrl.getHoveredHandle();

			switch (ctrl.getMode()) {
				case TRANSLATE -> drawTranslateGizmo(overlayPrims, origin, basis, r, hi);
				case ROTATE -> drawRotateGizmo(overlayPrims, origin, basis, r, hi, ctrl.isDragging() ? ctrl.getDragAngleDeltaDeg() : 0.0);
				case SCALE -> drawScaleGizmo(overlayPrims, origin, basis, r, hi);
			}

			if (ctrl.isDragging() && (hi == GizmoHandle.X || hi == GizmoHandle.Y || hi == GizmoHandle.Z)) {
				int idx = hi == GizmoHandle.X ? 0 : (hi == GizmoHandle.Y ? 1 : 2);
				overlayPrims.addLine(origin.add(basis[idx].scale(-24.0)), origin.add(basis[idx].scale(24.0)), 0x66FFE066, 1.5f);
			}

			String readout = ctrl.getDragReadout();
			if (ctrl.isDragging() && readout != null && !readout.isBlank()) {
				overlayPrims.addText(origin.add(0, r * 1.18, 0), readout, TextGizmo.Style.forColorAndCentered(COL_HIGHLIGHT));
			}
		}

		if (!depthPrims.isEmpty()) {
			depthPrims.submit(ctx.submitNodeCollector(), cam, false);
		}
		if (!overlayPrims.isEmpty()) {
			overlayPrims.submit(ctx.submitNodeCollector(), cam, true);
		}
	}

	private static void drawTranslateGizmo(DrawableGizmoPrimitives p, Vec3 origin, Vec3[] basis, double r, GizmoHandle hi) {
		int[] baseColors = {COL_X, COL_Y, COL_Z};
		GizmoHandle[] axisHandles = {GizmoHandle.X, GizmoHandle.Y, GizmoHandle.Z};
		String[] labels = {"X", "Y", "Z"};

		// Center dot
		p.addPoint(origin, hi == GizmoHandle.CENTER ? COL_HIGHLIGHT : 0xFFFFFFFF, 8.0f);

		// Plane squares
		double ps0 = r * 0.22;
		double ps1 = r * 0.44;
		drawPlaneQuad(p, origin, basis[0], basis[1], ps0, ps1, hi == GizmoHandle.XY ? COL_HIGHLIGHT : COL_Z);
		drawPlaneQuad(p, origin, basis[0], basis[2], ps0, ps1, hi == GizmoHandle.XZ ? COL_HIGHLIGHT : COL_Y);
		drawPlaneQuad(p, origin, basis[1], basis[2], ps0, ps1, hi == GizmoHandle.YZ ? COL_HIGHLIGHT : COL_X);

		for (int i = 0; i < 3; i++) {
			boolean active = hi == axisHandles[i];
			int col = active ? COL_HIGHLIGHT : baseColors[i];
			float width = active ? 5.0f : 3.5f;
			Vec3 tip = origin.add(basis[i].scale(r));
			p.addLine(origin, tip, col, width);

			// Arrowhead cone/pyramid fan
			Vec3 u = basis[(i + 1) % 3];
			Vec3 v = basis[(i + 2) % 3];
			Vec3 back = tip.add(basis[i].scale(-r * 0.16));
			double rad = r * 0.065;
			Vec3 apex = tip.add(basis[i].scale(r * 0.05));
			Vec3[] fan = new Vec3[10];
			fan[0] = apex;
			for (int s = 0; s <= 8; s++) {
				double ang = (Math.PI * 2.0 * s) / 8.0;
				fan[s + 1] = back.add(u.scale(Math.cos(ang) * rad)).add(v.scale(Math.sin(ang) * rad));
			}
			p.addTriangleFan(fan, col);
			p.addText(tip.add(basis[i].scale(r * 0.16)), labels[i], TextGizmo.Style.forColorAndCentered(col));
		}
	}

	private static void drawRotateGizmo(DrawableGizmoPrimitives p, Vec3 origin, Vec3[] basis, double r, GizmoHandle hi, double activeDeg) {
		int[] baseColors = {COL_X, COL_Y, COL_Z};
		GizmoHandle[] axisHandles = {GizmoHandle.X, GizmoHandle.Y, GizmoHandle.Z};
		int segs = 36;

		for (int a = 0; a < 3; a++) {
			boolean active = hi == axisHandles[a];
			int col = active ? COL_HIGHLIGHT : baseColors[a];
			float width = active ? 4.8f : 2.8f;
			Vec3 u = basis[(a + 1) % 3];
			Vec3 v = basis[(a + 2) % 3];
			Vec3 prev = null;
			for (int i = 0; i <= segs; i++) {
				double ang = (Math.PI * 2.0 * i) / segs;
				Vec3 cur = origin.add(u.scale(Math.cos(ang) * r)).add(v.scale(Math.sin(ang) * r));
				if (prev != null) {
					p.addLine(prev, cur, col, width);
				}
				prev = cur;
			}
			if (active && Math.abs(activeDeg) > 0.1) {
				int wedgeSteps = Math.max(4, Math.min(24, (int) (Math.abs(activeDeg) / 7.5)));
				Vec3[] fan = new Vec3[wedgeSteps + 2];
				fan[0] = origin;
				double radTotal = Math.toRadians(activeDeg);
				for (int i = 0; i <= wedgeSteps; i++) {
					double ang = radTotal * (i / (double) wedgeSteps);
					fan[i + 1] = origin.add(u.scale(Math.cos(ang) * r * 0.92)).add(v.scale(Math.sin(ang) * r * 0.92));
				}
				p.addTriangleFan(fan, 0x44FFE066);
			}
		}
	}

	private static void drawScaleGizmo(DrawableGizmoPrimitives p, Vec3 origin, Vec3[] basis, double r, GizmoHandle hi) {
		int[] baseColors = {COL_X, COL_Y, COL_Z};
		GizmoHandle[] axisHandles = {GizmoHandle.X, GizmoHandle.Y, GizmoHandle.Z};
		String[] labels = {"X", "Y", "Z"};

		double cubeHalf = r * 0.065;
		addFilledCube(p, origin, cubeHalf * 1.15, hi == GizmoHandle.CENTER ? COL_HIGHLIGHT : 0xFFFFFFFF);

		double ps0 = r * 0.22;
		double ps1 = r * 0.42;
		drawPlaneQuad(p, origin, basis[0], basis[1], ps0, ps1, hi == GizmoHandle.XY ? COL_HIGHLIGHT : COL_Z);
		drawPlaneQuad(p, origin, basis[0], basis[2], ps0, ps1, hi == GizmoHandle.XZ ? COL_HIGHLIGHT : COL_Y);
		drawPlaneQuad(p, origin, basis[1], basis[2], ps0, ps1, hi == GizmoHandle.YZ ? COL_HIGHLIGHT : COL_X);

		for (int i = 0; i < 3; i++) {
			boolean active = hi == axisHandles[i];
			int col = active ? COL_HIGHLIGHT : baseColors[i];
			float width = active ? 5.0f : 3.5f;
			Vec3 tip = origin.add(basis[i].scale(r));
			p.addLine(origin, tip, col, width);
			addFilledCube(p, tip, cubeHalf, col);
			p.addText(tip.add(basis[i].scale(r * 0.16)), labels[i], TextGizmo.Style.forColorAndCentered(col));
		}
	}

	private static void drawPlaneQuad(DrawableGizmoPrimitives p, Vec3 o, Vec3 u, Vec3 v, double s0, double s1, int rgb) {
		Vec3 a = o.add(u.scale(s0)).add(v.scale(s0));
		Vec3 b = o.add(u.scale(s1)).add(v.scale(s0));
		Vec3 c = o.add(u.scale(s1)).add(v.scale(s1));
		Vec3 d = o.add(u.scale(s0)).add(v.scale(s1));
		int fill = (rgb & 0x00FFFFFF) | 0x44000000;
		p.addQuad(a, b, c, d, fill);
		p.addLine(a, b, rgb, 1.5f);
		p.addLine(b, c, rgb, 1.5f);
		p.addLine(c, d, rgb, 1.5f);
		p.addLine(d, a, rgb, 1.5f);
	}

	private static void addFilledCube(DrawableGizmoPrimitives p, Vec3 c, double h, int col) {
		Vec3 v000 = c.add(-h, -h, -h);
		Vec3 v100 = c.add(h, -h, -h);
		Vec3 v110 = c.add(h, h, -h);
		Vec3 v010 = c.add(-h, h, -h);
		Vec3 v001 = c.add(-h, -h, h);
		Vec3 v101 = c.add(h, -h, h);
		Vec3 v111 = c.add(h, h, h);
		Vec3 v011 = c.add(-h, h, h);
		p.addQuad(v000, v100, v110, v010, col);
		p.addQuad(v001, v011, v111, v101, col);
		p.addQuad(v000, v001, v101, v100, col);
		p.addQuad(v010, v110, v111, v011, col);
		p.addQuad(v000, v010, v011, v001, col);
		p.addQuad(v100, v101, v111, v110, col);
	}

	private static void addWireBox(DrawableGizmoPrimitives p, AABB b, int col, float width) {
		Vec3 v000 = new Vec3(b.minX, b.minY, b.minZ);
		Vec3 v100 = new Vec3(b.maxX, b.minY, b.minZ);
		Vec3 v110 = new Vec3(b.maxX, b.maxY, b.minZ);
		Vec3 v010 = new Vec3(b.minX, b.maxY, b.minZ);
		Vec3 v001 = new Vec3(b.minX, b.minY, b.maxZ);
		Vec3 v101 = new Vec3(b.maxX, b.minY, b.maxZ);
		Vec3 v111 = new Vec3(b.maxX, b.maxY, b.maxZ);
		Vec3 v011 = new Vec3(b.minX, b.maxY, b.maxZ);
		p.addLine(v000, v100, col, width);
		p.addLine(v100, v110, col, width);
		p.addLine(v110, v010, col, width);
		p.addLine(v010, v000, col, width);
		p.addLine(v001, v101, col, width);
		p.addLine(v101, v111, col, width);
		p.addLine(v111, v011, col, width);
		p.addLine(v011, v001, col, width);
		p.addLine(v000, v001, col, width);
		p.addLine(v100, v101, col, width);
		p.addLine(v110, v111, col, width);
		p.addLine(v010, v011, col, width);
	}
}
