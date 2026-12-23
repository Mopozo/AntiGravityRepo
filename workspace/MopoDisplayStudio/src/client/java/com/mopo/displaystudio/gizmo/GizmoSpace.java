package com.mopo.displaystudio.gizmo;

public enum GizmoSpace {
	WORLD("World"),
	LOCAL("Local");

	public final String label;

	GizmoSpace(String label) {
		this.label = label;
	}

	public GizmoSpace toggle() {
		return this == WORLD ? LOCAL : WORLD;
	}
}
