package com.mopo.displaystudio.world;

public enum SelectionScope {
	PART("Part"),
	MODEL("Model"),
	GROUP("Group");

	public final String label;

	SelectionScope(String label) {
		this.label = label;
	}

	public SelectionScope next() {
		SelectionScope[] vals = values();
		return vals[(ordinal() + 1) % vals.length];
	}
}
