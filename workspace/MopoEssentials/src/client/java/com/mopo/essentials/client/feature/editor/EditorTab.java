package com.mopo.essentials.client.feature.editor;

public enum EditorTab {
	OVERVIEW("Overview", "Identity, Stack & Flags"),
	NAME_LORE("Name & Lore", "Display Name & Multi-Line Lore"),
	RGB_STUDIO("RGB & Gradients", "Birdflop Gradient Maker"),
	ENCHANTMENTS("Enchantments", "Any Enchantment & Level"),
	ATTRIBUTES("Attributes", "Custom Stat Modifiers"),
	VISUALS("Visuals & Gear", "Dye, Trims, Models & Tooltip"),
	HEAD_EDITOR("Head Editor", "Pixel Skin Editor & MineSkin Mint"),
	RAW_COMPONENTS("Components", "Edit Any DataComponent SNBT"),
	ARMOR_SET("Armor Set", "3D Gear Preview & Head Studio"),
	PRESETS("Presets", "Quick Item Library & Import"),
	THEME_BRIDGE("Theme & Setup", "Studio Accents & Plugin Bridge");

	private final String title;
	private final String subtitle;

	EditorTab(String title, String subtitle) {
		this.title = title;
		this.subtitle = subtitle;
	}

	public String title() {
		return title;
	}

	public String subtitle() {
		return subtitle;
	}
}
