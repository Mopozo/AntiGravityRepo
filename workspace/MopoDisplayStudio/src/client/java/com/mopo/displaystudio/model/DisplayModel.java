package com.mopo.displaystudio.model;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DisplayModel {
	public String id = UUID.randomUUID().toString();
	public String name = "Display Model";
	public String worldKey = "";
	public boolean showInAllWorlds = false;
	public boolean visible = true;
	public boolean locked = false;

	public double x = 0.0;
	public double y = 64.0;
	public double z = 0.0;

	public float rotX = 0f;
	public float rotY = 0f;
	public float rotZ = 0f;

	public float scaleX = 1f;
	public float scaleY = 1f;
	public float scaleZ = 1f;

	public List<DisplayPart> parts = new ArrayList<>();

	public DisplayModel() {
	}

	public DisplayModel(String name, String worldKey, double x, double y, double z) {
		this.name = name;
		this.worldKey = worldKey != null ? worldKey : "";
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public DisplayModel copy() {
		DisplayModel c = new DisplayModel();
		c.id = this.id;
		c.name = this.name;
		c.worldKey = this.worldKey;
		c.showInAllWorlds = this.showInAllWorlds;
		c.visible = this.visible;
		c.locked = this.locked;
		c.x = this.x;
		c.y = this.y;
		c.z = this.z;
		c.rotX = this.rotX;
		c.rotY = this.rotY;
		c.rotZ = this.rotZ;
		c.scaleX = this.scaleX;
		c.scaleY = this.scaleY;
		c.scaleZ = this.scaleZ;
		c.parts = new ArrayList<>();
		if (this.parts != null) {
			for (DisplayPart p : this.parts) {
				c.parts.add(p.copy());
			}
		}
		return c;
	}

	public DisplayModel duplicateAsNewModel(String newName, String newWorldKey, double nx, double ny, double nz) {
		DisplayModel c = copy();
		c.id = UUID.randomUUID().toString();
		c.name = newName;
		c.worldKey = newWorldKey != null ? newWorldKey : "";
		c.x = nx;
		c.y = ny;
		c.z = nz;
		for (DisplayPart p : c.parts) {
			p.id = UUID.randomUUID().toString();
		}
		return c;
	}

	public Quaternionf rootQuaternion() {
		return new Quaternionf().rotationXYZ(
				(float) Math.toRadians(rotX),
				(float) Math.toRadians(rotY),
				(float) Math.toRadians(rotZ)
		);
	}

	public boolean hasNonIdentityRootTransform() {
		return Math.abs(rotX) > 1e-4f
				|| Math.abs(rotY) > 1e-4f
				|| Math.abs(rotZ) > 1e-4f
				|| Math.abs(scaleX - 1f) > 1e-4f
				|| Math.abs(scaleY - 1f) > 1e-4f
				|| Math.abs(scaleZ - 1f) > 1e-4f;
	}

	public Vec3 computePartWorldPos(DisplayPart p) {
		Vector3f local = new Vector3f(p.offsetX * scaleX, p.offsetY * scaleY, p.offsetZ * scaleZ);
		rootQuaternion().transform(local);
		return new Vec3(x + local.x, y + local.y, z + local.z);
	}

	public Vec3 computePartVisualCenter(DisplayPart p) {
		Vec3 base = computePartWorldPos(p);
		if (p.kind == DisplayKind.BLOCK) {
			Vector3f t = new Vector3f(p.translationX + 0.5f * p.scaleX, p.translationY + 0.5f * p.scaleY, p.translationZ + 0.5f * p.scaleZ);
			t.mul(scaleX, scaleY, scaleZ);
			rootQuaternion().transform(t);
			return base.add(t.x, t.y, t.z);
		}
		Vector3f t = new Vector3f(p.translationX * scaleX, p.translationY * scaleY, p.translationZ * scaleZ);
		rootQuaternion().transform(t);
		return base.add(t.x, t.y, t.z);
	}

	public Transformation computeEffectiveTransformation(DisplayPart p) {
		if (!hasNonIdentityRootTransform()) {
			return p.toLocalTransformation();
		}
		if (p.resolveBillboard() == Display.BillboardConstraints.FIXED) {
			Matrix4f mat = new Matrix4f();
			mat.rotate(rootQuaternion());
			mat.scale(scaleX, scaleY, scaleZ);
			mat.rotateY((float) Math.toRadians(-p.yaw));
			mat.rotateX((float) Math.toRadians(p.pitch));
			mat.translate(p.translationX, p.translationY, p.translationZ);
			mat.rotate(p.leftQuaternion());
			mat.scale(p.scaleX, p.scaleY, p.scaleZ);
			mat.rotate(p.rightQuaternion());
			return new Transformation(mat);
		}
		return new Transformation(
				new Vector3f(p.translationX * scaleX, p.translationY * scaleY, p.translationZ * scaleZ),
				p.leftQuaternion(),
				new Vector3f(p.scaleX * scaleX, p.scaleY * scaleY, p.scaleZ * scaleZ),
				p.rightQuaternion()
		);
	}

	public Transformation computeFoldedPassengerTransformation(DisplayPart p) {
		Matrix4f mat = new Matrix4f();
		mat.rotate(rootQuaternion());
		mat.scale(scaleX, scaleY, scaleZ);
		mat.translate(p.offsetX, p.offsetY, p.offsetZ);
		if (p.resolveBillboard() == Display.BillboardConstraints.FIXED) {
			mat.rotateY((float) Math.toRadians(-p.yaw));
			mat.rotateX((float) Math.toRadians(p.pitch));
		}
		mat.translate(p.translationX, p.translationY, p.translationZ);
		mat.rotate(p.leftQuaternion());
		mat.scale(p.scaleX, p.scaleY, p.scaleZ);
		mat.rotate(p.rightQuaternion());
		return new Transformation(mat);
	}

	public AABB computePartWorldBounds(DisplayPart p) {
		Vec3 center = computePartVisualCenter(p);
		double sx = Math.max(0.25, Math.abs(p.scaleX * scaleX) * 0.5);
		double sy = Math.max(0.25, Math.abs(p.scaleY * scaleY) * 0.5);
		double sz = Math.max(0.25, Math.abs(p.scaleZ * scaleZ) * 0.5);
		if (p.kind == DisplayKind.TEXT) {
			sx = Math.max(sx, 0.55);
			sy = Math.max(sy, 0.25);
			sz = Math.max(sz, 0.25);
		}
		if (p.cullWidth > 0f) {
			sx = Math.max(sx, p.cullWidth * 0.5);
			sz = Math.max(sz, p.cullWidth * 0.5);
		}
		if (p.cullHeight > 0f) {
			sy = Math.max(sy, p.cullHeight * 0.5);
		}
		return new AABB(
				center.x - sx, center.y - sy, center.z - sz,
				center.x + sx, center.y + sy, center.z + sz
		);
	}

	public AABB computeModelWorldBounds() {
		if (parts == null || parts.isEmpty()) {
			return new AABB(x - 0.5, y - 0.5, z - 0.5, x + 0.5, y + 0.5, z + 0.5);
		}
		AABB union = null;
		for (DisplayPart p : parts) {
			if (!p.visible) continue;
			AABB b = computePartWorldBounds(p);
			union = union == null ? b : union.minmax(b);
		}
		return union != null ? union : new AABB(x - 0.5, y - 0.5, z - 0.5, x + 0.5, y + 0.5, z + 0.5);
	}

	public DisplayPart findPart(String partId) {
		if (partId == null || parts == null) return null;
		for (DisplayPart p : parts) {
			if (partId.equals(p.id)) return p;
		}
		return null;
	}

	public List<DisplayPart> getPartsInGroup(String group) {
		List<DisplayPart> out = new ArrayList<>();
		if (group == null || group.isBlank() || parts == null) return out;
		for (DisplayPart p : parts) {
			if (group.equalsIgnoreCase(p.group)) {
				out.add(p);
			}
		}
		return out;
	}
}
