package com.mopo.displaystudio.model;

public enum DisplayKind {
	BLOCK("Block", "B", 0x38D39F),
	ITEM("Item", "I", 0xF4B740),
	TEXT("Text", "T", 0x4FC3F7);

	public final String label;
	public final String badge;
	public final int accentRgb;

	DisplayKind(String label, String badge, int accentRgb) {
		this.label = label;
		this.badge = badge;
		this.accentRgb = accentRgb;
	}
}
