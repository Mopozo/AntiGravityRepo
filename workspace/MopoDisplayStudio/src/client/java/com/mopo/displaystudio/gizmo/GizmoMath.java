package com.mopo.displaystudio.gizmo;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class GizmoMath {
	public record Ray(Vec3 origin, Vec3 dir) {
	}

	private static Vec3 cameraPos = Vec3.ZERO;
	private static final Matrix4f viewRotationMatrix = new Matrix4f();
	private static final Matrix4f projectionMatrix = new Matrix4f();
	private static final Matrix4f viewProjMatrix = new Matrix4f();
	private static final Matrix4f invViewProjMatrix = new Matrix4f();
	private static boolean valid = false;

	private GizmoMath() {
	}

	public static void updateCamera(CameraRenderState cam) {
		if (cam == null || cam.pos == null || cam.projectionMatrix == null || cam.viewRotationMatrix == null) {
			valid = false;
			return;
		}
		cameraPos = cam.pos;
		viewRotationMatrix.set(cam.viewRotationMatrix);
		projectionMatrix.set(cam.projectionMatrix);
		viewProjMatrix.set(projectionMatrix).mul(viewRotationMatrix);
		invViewProjMatrix.set(viewProjMatrix).invert();
		valid = true;
	}

	public static boolean isValid() {
		return valid;
	}

	public static Vec3 cameraPos() {
		return cameraPos;
	}

	public static Ray screenToWorldRay(double guiMouseX, double guiMouseY, int guiW, int guiH) {
		if (!valid || guiW <= 0 || guiH <= 0) return null;
		float ndcX = (float) ((guiMouseX / (double) guiW) * 2.0 - 1.0);
		float ndcY = (float) (1.0 - (guiMouseY / (double) guiH) * 2.0);

		Vector4f nearClip = new Vector4f(ndcX, ndcY, -1.0f, 1.0f).mul(invViewProjMatrix);
		Vector4f farClip = new Vector4f(ndcX, ndcY, 1.0f, 1.0f).mul(invViewProjMatrix);
		if (Math.abs(nearClip.w) < 1e-6f || Math.abs(farClip.w) < 1e-6f) return null;
		nearClip.div(nearClip.w);
		farClip.div(farClip.w);

		Vec3 dir = new Vec3(
				farClip.x - nearClip.x,
				farClip.y - nearClip.y,
				farClip.z - nearClip.z
		);
		double len = dir.length();
		if (len < 1e-6) return null;
		return new Ray(cameraPos, dir.scale(1.0 / len));
	}

	public static Vec2 worldToScreen(Vec3 worldPos, int guiW, int guiH) {
		if (!valid || worldPos == null || guiW <= 0 || guiH <= 0) return null;
		float rx = (float) (worldPos.x - cameraPos.x);
		float ry = (float) (worldPos.y - cameraPos.y);
		float rz = (float) (worldPos.z - cameraPos.z);

		Vector4f clip = new Vector4f(rx, ry, rz, 1.0f).mul(viewProjMatrix);
		if (clip.w <= 0.001f) return null;
		float ndcX = clip.x / clip.w;
		float ndcY = clip.y / clip.w;
		float sx = (ndcX * 0.5f + 0.5f) * guiW;
		float sy = (0.5f - ndcY * 0.5f) * guiH;
		return new Vec2(sx, sy);
	}

	public static double intersectRayAabb(Ray ray, AABB box) {
		if (ray == null || box == null) return -1.0;
		double tMin = 0.0;
		double tMax = 1000.0;

		double[] orig = {ray.origin.x, ray.origin.y, ray.origin.z};
		double[] dir = {ray.dir.x, ray.dir.y, ray.dir.z};
		double[] min = {box.minX, box.minY, box.minZ};
		double[] max = {box.maxX, box.maxY, box.maxZ};

		for (int i = 0; i < 3; i++) {
			if (Math.abs(dir[i]) < 1e-8) {
				if (orig[i] < min[i] || orig[i] > max[i]) return -1.0;
			} else {
				double invD = 1.0 / dir[i];
				double t1 = (min[i] - orig[i]) * invD;
				double t2 = (max[i] - orig[i]) * invD;
				if (t1 > t2) {
					double tmp = t1;
					t1 = t2;
					t2 = tmp;
				}
				tMin = Math.max(tMin, t1);
				tMax = Math.min(tMax, t2);
				if (tMin > tMax) return -1.0;
			}
		}
		return tMin >= 0.0 ? tMin : -1.0;
	}

	public static Vec3 intersectRayPlane(Ray ray, Vec3 planePoint, Vec3 planeNormal) {
		if (ray == null || planePoint == null || planeNormal == null) return null;
		double denom = ray.dir.dot(planeNormal);
		if (Math.abs(denom) < 1e-6) return null;
		double t = planePoint.subtract(ray.origin).dot(planeNormal) / denom;
		if (t < 0.0) return null;
		return ray.origin.add(ray.dir.scale(t));
	}

	public static double closestParamOnAxis(Ray ray, Vec3 axisOrigin, Vec3 axisDir) {
		if (ray == null || axisOrigin == null || axisDir == null) return 0.0;
		Vec3 d1 = axisDir.normalize();
		Vec3 d2 = ray.dir.normalize();
		Vec3 r = axisOrigin.subtract(ray.origin);
		double a = d1.dot(d1);
		double e = d2.dot(d2);
		double f = d2.dot(r);
		double b = d1.dot(d2);
		double c = d1.dot(r);
		double denom = a * e - b * b;
		if (Math.abs(denom) < 1e-6) {
			return 0.0;
		}
		return (b * f - c * e) / denom;
	}

	public static double distPointToSegment2D(double px, double py, double ax, double ay, double bx, double by) {
		double abx = bx - ax;
		double aby = by - ay;
		double lenSq = abx * abx + aby * aby;
		if (lenSq < 1e-6) {
			double dx = px - ax;
			double dy = py - ay;
			return Math.sqrt(dx * dx + dy * dy);
		}
		double t = Math.clamp(((px - ax) * abx + (py - ay) * aby) / lenSq, 0.0, 1.0);
		double cx = ax + t * abx;
		double cy = ay + t * aby;
		double dx = px - cx;
		double dy = py - cy;
		return Math.sqrt(dx * dx + dy * dy);
	}

	public static double snap(double value, double step) {
		if (step <= 1e-6) return value;
		return Math.round(value / step) * step;
	}

	public static Vec3[] orthonormalBasisFromNormal(Vec3 normal) {
		Vec3 n = normal.normalize();
		Vec3 helper = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		Vec3 u = n.cross(helper).normalize();
		Vec3 v = n.cross(u).normalize();
		return new Vec3[]{u, v};
	}
}
