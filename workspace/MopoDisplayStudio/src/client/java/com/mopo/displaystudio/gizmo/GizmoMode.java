package com.mopo.displaystudio.gizmo;

public enum GizmoMode {
	TRANSLATE("Move", "G"),
	ROTATE("Rotate", "R"),
	SCALE("Scale", "S");

	public final String label;
	public final String hotkey;

	GizmoMode(String label, String hotkey) {
		this.label = label;
		this.hotkey = hotkey;
	}
}
