package com.mopo.displaystudio.gizmo;

import com.mopo.displaystudio.model.DisplayModel;
import com.mopo.displaystudio.model.DisplayPart;
import com.mopo.displaystudio.world.ClientDisplayWorldManager;
import com.mopo.displaystudio.world.SelectionScope;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

public final class GizmoController {
	private static final GizmoController INSTANCE = new GizmoController();

	private GizmoMode mode = GizmoMode.TRANSLATE;
	private GizmoSpace space = GizmoSpace.WORLD;
	private boolean snapEnabled = false;
	private double moveSnap = 0.25;
	private double rotSnap = 15.0;
	private double scaleSnap = 0.25;

	private GizmoHandle hoveredHandle = GizmoHandle.NONE;
	private GizmoHandle activeHandle = GizmoHandle.NONE;
	private boolean dragging = false;
	private String dragReadout = "";

	// Drag snapshot
	private DisplayModel dragStartModel = null;
	private Vec3 dragOrigin = Vec3.ZERO;
	private Vec3[] dragBasis = new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};
	private double dragStartAxisParam = 0.0;
	private Vec3 dragStartPlaneHit = null;
	private Vec3 dragPlaneNormal = new Vec3(0, 1, 0);
	private Vec3 dragStartRotVec = null;
	private double dragAngleDeltaDeg = 0.0;
	private double dragStartScreenX = 0.0;
	private double dragStartScreenY = 0.0;
	private double dragRadius = 1.0;

	private GizmoController() {
	}

	public static GizmoController get() {
		return INSTANCE;
	}

	public GizmoMode getMode() {
		return mode;
	}

	public void setMode(GizmoMode mode) {
		this.mode = mode != null ? mode : GizmoMode.TRANSLATE;
	}

	public GizmoSpace getSpace() {
		return space;
	}

	public void setSpace(GizmoSpace space) {
		this.space = space != null ? space : GizmoSpace.WORLD;
	}

	public boolean isSnapEnabled() {
		return snapEnabled;
	}

	public void setSnapEnabled(boolean snapEnabled) {
		this.snapEnabled = snapEnabled;
	}

	public double getMoveSnap() {
		return moveSnap;
	}

	public double getRotSnap() {
		return rotSnap;
	}

	public double getScaleSnap() {
		return scaleSnap;
	}

	public GizmoHandle getHoveredHandle() {
		return hoveredHandle;
	}

	public GizmoHandle getActiveHandle() {
		return activeHandle;
	}

	public boolean isDragging() {
		return dragging;
	}

	public String getDragReadout() {
		return dragReadout;
	}

	public double getDragAngleDeltaDeg() {
		return dragAngleDeltaDeg;
	}

	public Vec3 getGizmoOrigin(DisplayModel model, DisplayPart part, SelectionScope scope) {
		if (model == null) return null;
		if (scope == SelectionScope.MODEL || part == null) {
			return new Vec3(model.x, model.y, model.z);
		}
		if (scope == SelectionScope.GROUP && !part.group.isBlank()) {
			List<DisplayPart> grp = model.getPartsInGroup(part.group);
			if (!grp.isEmpty()) {
				double sx = 0, sy = 0, sz = 0;
				for (DisplayPart gp : grp) {
					Vec3 c = model.computePartVisualCenter(gp);
					sx += c.x;
					sy += c.y;
					sz += c.z;
				}
				return new Vec3(sx / grp.size(), sy / grp.size(), sz / grp.size());
			}
		}
		return model.computePartVisualCenter(part);
	}

	public Vec3[] getGizmoBasis(DisplayModel model, DisplayPart part, SelectionScope scope) {
		if (space == GizmoSpace.WORLD || model == null) {
			return new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};
		}
		Quaternionf q = model.rootQuaternion();
		if (scope == SelectionScope.PART && part != null) {
			q.mul(part.leftQuaternion());
		}
		Vector3f x = q.transform(new Vector3f(1, 0, 0));
		Vector3f y = q.transform(new Vector3f(0, 1, 0));
		Vector3f z = q.transform(new Vector3f(0, 0, 1));
		return new Vec3[]{
				new Vec3(x.x, x.y, x.z).normalize(),
				new Vec3(y.x, y.y, y.z).normalize(),
				new Vec3(z.x, z.y, z.z).normalize()
		};
	}

	public double getGizmoRadius(Vec3 origin) {
		if (origin == null || !GizmoMath.isValid()) return 1.0;
		double dist = origin.distanceTo(GizmoMath.cameraPos());
		return Math.clamp(dist * 0.16, 0.45, 5.5);
	}

	public void updateHover(double mouseX, double mouseY, int guiW, int guiH) {
		if (dragging) return;
		hoveredHandle = hitTest(mouseX, mouseY, guiW, guiH);
	}

	public GizmoHandle hitTest(double mouseX, double mouseY, int guiW, int guiH) {
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel model = mgr.getSelectedModel();
		if (model == null || !GizmoMath.isValid()) return GizmoHandle.NONE;
		DisplayPart part = mgr.getSelectedPart();
		Vec3 origin = getGizmoOrigin(model, part, mgr.getSelectionScope());
		if (origin == null) return GizmoHandle.NONE;

		Vec3[] basis = getGizmoBasis(model, part, mgr.getSelectionScope());
		double radius = getGizmoRadius(origin);

		Vec2 sOrigin = GizmoMath.worldToScreen(origin, guiW, guiH);
		if (sOrigin == null) return GizmoHandle.NONE;

		// Center handle priority for Translate & Scale
		if (mode != GizmoMode.ROTATE) {
			double dCenter = Math.hypot(mouseX - sOrigin.x, mouseY - sOrigin.y);
			if (dCenter <= 9.0) {
				return GizmoHandle.CENTER;
			}
		}

		// Plane handles for Translate & Scale
		if (mode == GizmoMode.TRANSLATE || mode == GizmoMode.SCALE) {
			double planeDist = radius * 0.34;
			Vec2 pXY = GizmoMath.worldToScreen(origin.add(basis[0].scale(planeDist)).add(basis[1].scale(planeDist)), guiW, guiH);
			Vec2 pXZ = GizmoMath.worldToScreen(origin.add(basis[0].scale(planeDist)).add(basis[2].scale(planeDist)), guiW, guiH);
			Vec2 pYZ = GizmoMath.worldToScreen(origin.add(basis[1].scale(planeDist)).add(basis[2].scale(planeDist)), guiW, guiH);

			if (pXY != null && Math.hypot(mouseX - pXY.x, mouseY - pXY.y) <= 10.0) return GizmoHandle.XY;
			if (pXZ != null && Math.hypot(mouseX - pXZ.x, mouseY - pXZ.y) <= 10.0) return GizmoHandle.XZ;
			if (pYZ != null && Math.hypot(mouseX - pYZ.x, mouseY - pYZ.y) <= 10.0) return GizmoHandle.YZ;
		}

		double bestDist = 11.0;
		GizmoHandle best = GizmoHandle.NONE;

		if (mode == GizmoMode.ROTATE) {
			GizmoHandle[] handles = {GizmoHandle.X, GizmoHandle.Y, GizmoHandle.Z};
			int segs = 36;
			for (int a = 0; a < 3; a++) {
				Vec3 u = basis[(a + 1) % 3];
				Vec3 v = basis[(a + 2) % 3];
				Vec2 prev = null;
				for (int i = 0; i <= segs; i++) {
					double ang = (Math.PI * 2.0 * i) / segs;
					Vec3 pt = origin.add(u.scale(Math.cos(ang) * radius)).add(v.scale(Math.sin(ang) * radius));
					Vec2 cur = GizmoMath.worldToScreen(pt, guiW, guiH);
					if (prev != null && cur != null) {
						double d = GizmoMath.distPointToSegment2D(mouseX, mouseY, prev.x, prev.y, cur.x, cur.y);
						if (d < bestDist) {
							bestDist = d;
							best = handles[a];
						}
					}
					prev = cur;
				}
			}
			return best;
		}

		// Axis shafts for Translate / Scale
		GizmoHandle[] handles = {GizmoHandle.X, GizmoHandle.Y, GizmoHandle.Z};
		for (int i = 0; i < 3; i++) {
			Vec3 end = origin.add(basis[i].scale(radius));
			Vec2 sEnd = GizmoMath.worldToScreen(end, guiW, guiH);
			if (sEnd == null) continue;
			double d = GizmoMath.distPointToSegment2D(mouseX, mouseY, sOrigin.x, sOrigin.y, sEnd.x, sEnd.y);
			if (d < bestDist) {
				bestDist = d;
				best = handles[i];
			}
		}
		return best;
	}

	public boolean beginDrag(double mouseX, double mouseY, int guiW, int guiH) {
		GizmoHandle hit = hitTest(mouseX, mouseY, guiW, guiH);
		if (hit == GizmoHandle.NONE) return false;

		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel model = mgr.getSelectedModel();
		if (model == null) return false;
		DisplayPart part = mgr.getSelectedPart();

		GizmoMath.Ray ray = GizmoMath.screenToWorldRay(mouseX, mouseY, guiW, guiH);
		if (ray == null) return false;

		mgr.pushUndoSnapshot();
		this.dragStartModel = model.copy();
		this.dragOrigin = getGizmoOrigin(model, part, mgr.getSelectionScope());
		this.dragBasis = getGizmoBasis(model, part, mgr.getSelectionScope());
		this.dragRadius = getGizmoRadius(dragOrigin);
		this.activeHandle = hit;
		this.hoveredHandle = hit;
		this.dragging = true;
		this.dragAngleDeltaDeg = 0.0;
		this.dragReadout = "";
		this.dragStartScreenX = mouseX;
		this.dragStartScreenY = mouseY;

		switch (hit) {
			case X -> {
				dragStartAxisParam = GizmoMath.closestParamOnAxis(ray, dragOrigin, dragBasis[0]);
				dragPlaneNormal = dragBasis[0];
			}
			case Y -> {
				dragStartAxisParam = GizmoMath.closestParamOnAxis(ray, dragOrigin, dragBasis[1]);
				dragPlaneNormal = dragBasis[1];
			}
			case Z -> {
				dragStartAxisParam = GizmoMath.closestParamOnAxis(ray, dragOrigin, dragBasis[2]);
				dragPlaneNormal = dragBasis[2];
			}
			case XY -> dragPlaneNormal = dragBasis[2];
			case XZ -> dragPlaneNormal = dragBasis[1];
			case YZ -> dragPlaneNormal = dragBasis[0];
			case CENTER -> dragPlaneNormal = GizmoMath.cameraPos().subtract(dragOrigin).normalize();
			default -> {
			}
		}

		dragStartPlaneHit = GizmoMath.intersectRayPlane(ray, dragOrigin, dragPlaneNormal);
		if (mode == GizmoMode.ROTATE && dragStartPlaneHit != null) {
			Vec3 v = dragStartPlaneHit.subtract(dragOrigin);
			dragStartRotVec = v.lengthSqr() > 1e-6 ? v.normalize() : null;
		} else {
			dragStartRotVec = null;
		}
		return true;
	}

	public boolean updateDrag(double mouseX, double mouseY, int guiW, int guiH) {
		if (!dragging || dragStartModel == null) return false;
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel model = mgr.getSelectedModel();
		if (model == null) {
			endDrag();
			return false;
		}
		DisplayPart part = mgr.getSelectedPart();
		GizmoMath.Ray ray = GizmoMath.screenToWorldRay(mouseX, mouseY, guiW, guiH);
		if (ray == null) return false;

		Minecraft mc = Minecraft.getInstance();
		boolean fine = mc != null && mc.hasShiftDown();
		boolean ctrl = mc != null && mc.hasControlDown();
		boolean doSnap = snapEnabled ^ ctrl;
		double fineMult = fine ? 0.1 : 1.0;
		SelectionScope scope = mgr.getSelectionScope();

		if (mode == GizmoMode.TRANSLATE) {
			Vec3 worldDelta = Vec3.ZERO;
			if (activeHandle == GizmoHandle.X || activeHandle == GizmoHandle.Y || activeHandle == GizmoHandle.Z) {
				int idx = activeHandle == GizmoHandle.X ? 0 : (activeHandle == GizmoHandle.Y ? 1 : 2);
				double cur = GizmoMath.closestParamOnAxis(ray, dragOrigin, dragBasis[idx]);
				double delta = (cur - dragStartAxisParam) * fineMult;
				if (doSnap) delta = GizmoMath.snap(delta, moveSnap);
				worldDelta = dragBasis[idx].scale(delta);
				dragReadout = String.format(Locale.ROOT, "Δ%s %+.2f", activeHandle.name(), delta);
			} else {
				Vec3 hit = GizmoMath.intersectRayPlane(ray, dragOrigin, dragPlaneNormal);
				if (hit != null && dragStartPlaneHit != null) {
					worldDelta = hit.subtract(dragStartPlaneHit).scale(fineMult);
					if (doSnap) {
						worldDelta = new Vec3(
								GizmoMath.snap(worldDelta.x, moveSnap),
								GizmoMath.snap(worldDelta.y, moveSnap),
								GizmoMath.snap(worldDelta.z, moveSnap)
						);
					}
					dragReadout = String.format(Locale.ROOT, "Δ(%+.2f, %+.2f, %+.2f)", worldDelta.x, worldDelta.y, worldDelta.z);
				}
			}
			applyTranslation(model, part, scope, worldDelta);
		} else if (mode == GizmoMode.ROTATE) {
			Vec3 hit = GizmoMath.intersectRayPlane(ray, dragOrigin, dragPlaneNormal);
			if (hit != null && dragStartRotVec != null) {
				Vec3 cur = hit.subtract(dragOrigin);
				if (cur.lengthSqr() > 1e-6) {
					cur = cur.normalize();
					double sin = dragStartRotVec.cross(cur).dot(dragPlaneNormal);
					double cos = Math.clamp(dragStartRotVec.dot(cur), -1.0, 1.0);
					double deg = Math.toDegrees(Math.atan2(sin, cos)) * fineMult;
					if (doSnap) deg = GizmoMath.snap(deg, rotSnap);
					dragAngleDeltaDeg = deg;
					applyRotation(model, part, scope, activeHandle, (float) deg);
					dragReadout = String.format(Locale.ROOT, "Rot %s %+.1f°", activeHandle.name(), deg);
				}
			}
		} else if (mode == GizmoMode.SCALE) {
			double sx = 1.0, sy = 1.0, sz = 1.0;
			if (activeHandle == GizmoHandle.CENTER) {
				double pxDelta = (mouseX - dragStartScreenX) * 0.012 * fineMult;
				double uniform = Math.max(0.05, 1.0 + pxDelta);
				if (doSnap) uniform = Math.max(0.05, GizmoMath.snap(uniform, scaleSnap));
				sx = sy = sz = uniform;
				dragReadout = String.format(Locale.ROOT, "Scale %.2fx", uniform);
			} else if (activeHandle == GizmoHandle.X || activeHandle == GizmoHandle.Y || activeHandle == GizmoHandle.Z) {
				int idx = activeHandle == GizmoHandle.X ? 0 : (activeHandle == GizmoHandle.Y ? 1 : 2);
				double cur = GizmoMath.closestParamOnAxis(ray, dragOrigin, dragBasis[idx]);
				double factor = Math.max(0.05, 1.0 + ((cur - dragStartAxisParam) / Math.max(0.3, dragRadius)) * fineMult);
				if (doSnap) factor = Math.max(0.05, GizmoMath.snap(factor, scaleSnap));
				if (idx == 0) sx = factor;
				else if (idx == 1) sy = factor;
				else sz = factor;
				dragReadout = String.format(Locale.ROOT, "Scale %s %.2fx", activeHandle.name(), factor);
			} else {
				Vec3 hit = GizmoMath.intersectRayPlane(ray, dragOrigin, dragPlaneNormal);
				if (hit != null && dragStartPlaneHit != null) {
					double d = (hit.distanceTo(dragOrigin) - dragStartPlaneHit.distanceTo(dragOrigin)) / Math.max(0.3, dragRadius);
					double factor = Math.max(0.05, 1.0 + d * fineMult);
					if (doSnap) factor = Math.max(0.05, GizmoMath.snap(factor, scaleSnap));
					if (activeHandle == GizmoHandle.XY) {
						sx = sy = factor;
					} else if (activeHandle == GizmoHandle.XZ) {
						sx = sz = factor;
					} else if (activeHandle == GizmoHandle.YZ) {
						sy = sz = factor;
					}
					dragReadout = String.format(Locale.ROOT, "Scale %s %.2fx", activeHandle.name(), factor);
				}
			}
			applyScale(model, part, scope, (float) sx, (float) sy, (float) sz);
		}

		mgr.markDirty();
		mgr.syncModel(model);
		return true;
	}

	private void applyTranslation(DisplayModel model, DisplayPart part, SelectionScope scope, Vec3 worldDelta) {
		if (scope == SelectionScope.MODEL || part == null) {
			model.x = dragStartModel.x + worldDelta.x;
			model.y = dragStartModel.y + worldDelta.y;
			model.z = dragStartModel.z + worldDelta.z;
			return;
		}
		Vector3f local = new Vector3f((float) worldDelta.x, (float) worldDelta.y, (float) worldDelta.z);
		dragStartModel.rootQuaternion().conjugate().transform(local);
		float lx = local.x / Math.max(0.001f, dragStartModel.scaleX);
		float ly = local.y / Math.max(0.001f, dragStartModel.scaleY);
		float lz = local.z / Math.max(0.001f, dragStartModel.scaleZ);

		if (scope == SelectionScope.GROUP && !part.group.isBlank()) {
			for (int i = 0; i < model.parts.size() && i < dragStartModel.parts.size(); i++) {
				DisplayPart p = model.parts.get(i);
				DisplayPart sp = dragStartModel.parts.get(i);
				if (part.group.equalsIgnoreCase(sp.group)) {
					p.offsetX = sp.offsetX + lx;
					p.offsetY = sp.offsetY + ly;
					p.offsetZ = sp.offsetZ + lz;
				}
			}
		} else {
			DisplayPart sp = dragStartModel.findPart(part.id);
			if (sp != null) {
				part.offsetX = sp.offsetX + lx;
				part.offsetY = sp.offsetY + ly;
				part.offsetZ = sp.offsetZ + lz;
			}
		}
	}

	private void applyRotation(DisplayModel model, DisplayPart part, SelectionScope scope, GizmoHandle handle, float deg) {
		if (scope == SelectionScope.MODEL || part == null) {
			model.rotX = dragStartModel.rotX + (handle == GizmoHandle.X ? deg : 0f);
			model.rotY = dragStartModel.rotY + (handle == GizmoHandle.Y ? deg : 0f);
			model.rotZ = dragStartModel.rotZ + (handle == GizmoHandle.Z ? deg : 0f);
			return;
		}
		if (scope == SelectionScope.GROUP && !part.group.isBlank()) {
			for (int i = 0; i < model.parts.size() && i < dragStartModel.parts.size(); i++) {
				DisplayPart p = model.parts.get(i);
				DisplayPart sp = dragStartModel.parts.get(i);
				if (part.group.equalsIgnoreCase(sp.group)) {
					p.leftRotX = sp.leftRotX + (handle == GizmoHandle.X ? deg : 0f);
					p.leftRotY = sp.leftRotY + (handle == GizmoHandle.Y ? deg : 0f);
					p.leftRotZ = sp.leftRotZ + (handle == GizmoHandle.Z ? deg : 0f);
				}
			}
		} else {
			DisplayPart sp = dragStartModel.findPart(part.id);
			if (sp != null) {
				part.leftRotX = sp.leftRotX + (handle == GizmoHandle.X ? deg : 0f);
				part.leftRotY = sp.leftRotY + (handle == GizmoHandle.Y ? deg : 0f);
				part.leftRotZ = sp.leftRotZ + (handle == GizmoHandle.Z ? deg : 0f);
			}
		}
	}

	private void applyScale(DisplayModel model, DisplayPart part, SelectionScope scope, float sx, float sy, float sz) {
		if (scope == SelectionScope.MODEL || part == null) {
			model.scaleX = Math.max(0.05f, dragStartModel.scaleX * sx);
			model.scaleY = Math.max(0.05f, dragStartModel.scaleY * sy);
			model.scaleZ = Math.max(0.05f, dragStartModel.scaleZ * sz);
			return;
		}
		if (scope == SelectionScope.GROUP && !part.group.isBlank()) {
			for (int i = 0; i < model.parts.size() && i < dragStartModel.parts.size(); i++) {
				DisplayPart p = model.parts.get(i);
				DisplayPart sp = dragStartModel.parts.get(i);
				if (part.group.equalsIgnoreCase(sp.group)) {
					p.scaleX = Math.max(0.05f, sp.scaleX * sx);
					p.scaleY = Math.max(0.05f, sp.scaleY * sy);
					p.scaleZ = Math.max(0.05f, sp.scaleZ * sz);
				}
			}
		} else {
			DisplayPart sp = dragStartModel.findPart(part.id);
			if (sp != null) {
				part.scaleX = Math.max(0.05f, sp.scaleX * sx);
				part.scaleY = Math.max(0.05f, sp.scaleY * sy);
				part.scaleZ = Math.max(0.05f, sp.scaleZ * sz);
			}
		}
	}

	public void endDrag() {
		dragging = false;
		activeHandle = GizmoHandle.NONE;
		dragStartModel = null;
		dragStartPlaneHit = null;
		dragStartRotVec = null;
		dragAngleDeltaDeg = 0.0;
		dragReadout = "";
	}

	public boolean pickInWorld(double mouseX, double mouseY, int guiW, int guiH) {
		GizmoMath.Ray ray = GizmoMath.screenToWorldRay(mouseX, mouseY, guiW, guiH);
		if (ray == null) return false;
		Minecraft mc = Minecraft.getInstance();
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();

		double bestT = Double.MAX_VALUE;
		DisplayModel bestModel = null;
		DisplayPart bestPart = null;

		for (DisplayModel m : mgr.getVisibleModelsInCurrentWorld(mc)) {
			for (DisplayPart p : m.parts) {
				if (!p.visible) continue;
				AABB box = m.computePartWorldBounds(p).inflate(0.08);
				double t = GizmoMath.intersectRayAabb(ray, box);
				if (t >= 0.0 && t < bestT) {
					bestT = t;
					bestModel = m;
					bestPart = p;
				}
			}
		}

		if (bestModel != null && bestPart != null) {
			mgr.select(bestModel.id, bestPart.id);
			return true;
		}
		return false;
	}

	public void nudgeSelection(int dx, int dy, int dz, boolean fine) {
		ClientDisplayWorldManager mgr = ClientDisplayWorldManager.get();
		DisplayModel m = mgr.getSelectedModel();
		if (m == null) return;
		double step = fine ? 0.05 : (snapEnabled ? moveSnap : 0.25);
		mgr.pushUndoSnapshot();
		SelectionScope scope = mgr.getSelectionScope();
		DisplayPart p = mgr.getSelectedPart();
		if (scope == SelectionScope.MODEL || p == null) {
			m.x += dx * step;
			m.y += dy * step;
			m.z += dz * step;
		} else if (scope == SelectionScope.GROUP && !p.group.isBlank()) {
			for (DisplayPart gp : m.getPartsInGroup(p.group)) {
				gp.offsetX += (float) (dx * step);
				gp.offsetY += (float) (dy * step);
				gp.offsetZ += (float) (dz * step);
			}
		} else {
			p.offsetX += (float) (dx * step);
			p.offsetY += (float) (dy * step);
			p.offsetZ += (float) (dz * step);
		}
		mgr.markDirty();
		mgr.syncModel(m);
	}
}
