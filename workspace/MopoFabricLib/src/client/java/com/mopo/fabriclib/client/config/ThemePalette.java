package com.mopo.fabriclib.client.config;

public class ThemePalette {
	public enum ColorRole {
		WINDOW_BG("Window BG", "Main outer studio frame fill"),
		CARD_BG("Card / Panel BG", "Content & preview card backgrounds"),
		HEADER_BG("Header BG", "Top title bar fill"),
		FOOTER_BG("Footer BG", "Bottom status bar fill"),
		SLOT_WELL_BG("Slot Well BG", "Sliders, inputs, list & showcase wells"),
		BORDER_SUBTLE("Subtle Border", "Standard card & control borders"),
		BORDER_BRIGHT("Bright Border", "Highlighted & showcase borders"),
		TEXT_PRIMARY("Primary Text", "Headers, primary labels & button text"),
		TEXT_SECONDARY("Secondary Text", "Section subtitles & secondary values"),
		TEXT_MUTED("Muted Text", "Hints, disabled text & metadata"),
		BUTTON_BG("Button Fill", "Standard & chip button fill"),
		BUTTON_SELECTED_BG("Selected Fill", "Selected/active button & toggle card fill"),
		HOVER_GLOW("Hover / Glow", "Button hover tint & edge glow"),
		DANGER_COLOR("Danger", "Delete, reset & close button accent"),
		SUCCESS_COLOR("Success", "Success status & confirm highlights"),
		ACCENT_1("Accent 1", "Primary gradient & highlight accent"),
		ACCENT_2("Accent 2", "Secondary gradient & glow accent"),
		PIXEL_SELECT("Pixel Selection", "Head editor loose-group selected pixel highlight");

		private final String label;
		private final String description;

		ColorRole(String label, String description) {
			this.label = label;
			this.description = description;
		}

		public String label() {
			return label;
		}

		public String description() {
			return description;
		}
	}

	public int windowBg;
	public int cardBg;
	public int headerBg;
	public int footerBg;
	public int slotWellBg;
	public int borderSubtle;
	public int borderBright;
	public int textPrimary;
	public int textSecondary;
	public int textMuted;
	public int buttonBg;
	public int buttonSelectedBg;
	public int hoverGlow;
	public int dangerColor;
	public int successColor;
	public int accent1;
	public int accent2;
	public int pixelSelect = -1;

	public ThemePalette() {
	}

	public ThemePalette(int windowBg, int cardBg, int headerBg, int footerBg, int slotWellBg,
	                    int borderSubtle, int borderBright,
	                    int textPrimary, int textSecondary, int textMuted,
	                    int buttonBg, int buttonSelectedBg, int hoverGlow,
	                    int dangerColor, int successColor,
	                    int accent1, int accent2) {
		this(windowBg, cardBg, headerBg, footerBg, slotWellBg,
				borderSubtle, borderBright,
				textPrimary, textSecondary, textMuted,
				buttonBg, buttonSelectedBg, hoverGlow,
				dangerColor, successColor,
				accent1, accent2, 0x00F0FF);
	}

	public ThemePalette(int windowBg, int cardBg, int headerBg, int footerBg, int slotWellBg,
	                    int borderSubtle, int borderBright,
	                    int textPrimary, int textSecondary, int textMuted,
	                    int buttonBg, int buttonSelectedBg, int hoverGlow,
	                    int dangerColor, int successColor,
	                    int accent1, int accent2, int pixelSelect) {
		this.windowBg = windowBg & 0xFFFFFF;
		this.cardBg = cardBg & 0xFFFFFF;
		this.headerBg = headerBg & 0xFFFFFF;
		this.footerBg = footerBg & 0xFFFFFF;
		this.slotWellBg = slotWellBg & 0xFFFFFF;
		this.borderSubtle = borderSubtle & 0xFFFFFF;
		this.borderBright = borderBright & 0xFFFFFF;
		this.textPrimary = textPrimary & 0xFFFFFF;
		this.textSecondary = textSecondary & 0xFFFFFF;
		this.textMuted = textMuted & 0xFFFFFF;
		this.buttonBg = buttonBg & 0xFFFFFF;
		this.buttonSelectedBg = buttonSelectedBg & 0xFFFFFF;
		this.hoverGlow = hoverGlow & 0xFFFFFF;
		this.dangerColor = dangerColor & 0xFFFFFF;
		this.successColor = successColor & 0xFFFFFF;
		this.accent1 = accent1 & 0xFFFFFF;
		this.accent2 = accent2 & 0xFFFFFF;
		this.pixelSelect = pixelSelect & 0xFFFFFF;
	}

	public ThemePalette copy() {
		return new ThemePalette(
				windowBg, cardBg, headerBg, footerBg, slotWellBg,
				borderSubtle, borderBright,
				textPrimary, textSecondary, textMuted,
				buttonBg, buttonSelectedBg, hoverGlow,
				dangerColor, successColor,
				accent1, accent2, pixelSelect
		);
	}

	public int get(ColorRole role) {
		return switch (role) {
			case WINDOW_BG -> windowBg;
			case CARD_BG -> cardBg;
			case HEADER_BG -> headerBg;
			case FOOTER_BG -> footerBg;
			case SLOT_WELL_BG -> slotWellBg;
			case BORDER_SUBTLE -> borderSubtle;
			case BORDER_BRIGHT -> borderBright;
			case TEXT_PRIMARY -> textPrimary;
			case TEXT_SECONDARY -> textSecondary;
			case TEXT_MUTED -> textMuted;
			case BUTTON_BG -> buttonBg;
			case BUTTON_SELECTED_BG -> buttonSelectedBg;
			case HOVER_GLOW -> hoverGlow;
			case DANGER_COLOR -> dangerColor;
			case SUCCESS_COLOR -> successColor;
			case ACCENT_1 -> accent1;
			case ACCENT_2 -> accent2;
			case PIXEL_SELECT -> pixelSelect;
		};
	}

	public void set(ColorRole role, int rgb) {
		int c = rgb & 0xFFFFFF;
		switch (role) {
			case WINDOW_BG -> windowBg = c;
			case CARD_BG -> cardBg = c;
			case HEADER_BG -> headerBg = c;
			case FOOTER_BG -> footerBg = c;
			case SLOT_WELL_BG -> slotWellBg = c;
			case BORDER_SUBTLE -> borderSubtle = c;
			case BORDER_BRIGHT -> borderBright = c;
			case TEXT_PRIMARY -> textPrimary = c;
			case TEXT_SECONDARY -> textSecondary = c;
			case TEXT_MUTED -> textMuted = c;
			case BUTTON_BG -> buttonBg = c;
			case BUTTON_SELECTED_BG -> buttonSelectedBg = c;
			case HOVER_GLOW -> hoverGlow = c;
			case DANGER_COLOR -> dangerColor = c;
			case SUCCESS_COLOR -> successColor = c;
			case ACCENT_1 -> accent1 = c;
			case ACCENT_2 -> accent2 = c;
			case PIXEL_SELECT -> pixelSelect = c;
		}
	}

	public void fillMissing(ThemePalette fallback) {
		if (windowBg == 0 && fallback.windowBg != 0) windowBg = fallback.windowBg;
		if (pixelSelect < 0) pixelSelect = fallback.pixelSelect;
		windowBg &= 0xFFFFFF;
		cardBg &= 0xFFFFFF;
		headerBg &= 0xFFFFFF;
		footerBg &= 0xFFFFFF;
		slotWellBg &= 0xFFFFFF;
		borderSubtle &= 0xFFFFFF;
		borderBright &= 0xFFFFFF;
		textPrimary &= 0xFFFFFF;
		textSecondary &= 0xFFFFFF;
		textMuted &= 0xFFFFFF;
		buttonBg &= 0xFFFFFF;
		buttonSelectedBg &= 0xFFFFFF;
		hoverGlow &= 0xFFFFFF;
		dangerColor &= 0xFFFFFF;
		successColor &= 0xFFFFFF;
		accent1 &= 0xFFFFFF;
		accent2 &= 0xFFFFFF;
		pixelSelect &= 0xFFFFFF;
	}
}
