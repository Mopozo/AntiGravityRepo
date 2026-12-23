package com.mopo.fabriclib.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

public abstract class StudioTab {
	@FunctionalInterface
	public interface WidgetAdder {
		<T extends AbstractWidget> T add(T widget);
	}

	protected int x;
	protected int y;
	protected int width;
	protected int height;

	public final void init(int x, int y, int width, int height, Font font, WidgetAdder adder) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		build(font, adder);
	}

	protected abstract void build(Font font, WidgetAdder adder);

	public void renderOverlay(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
	}

	public void tick() {
	}

	public void onDeactivated() {
	}

	public boolean onMouseClickedOverlay(MouseButtonEvent event, boolean doubleClick) {
		return false;
	}

	public boolean onMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return false;
	}

	public boolean onMouseReleased(MouseButtonEvent event) {
		return false;
	}

	public boolean onKeyPressed(KeyEvent event) {
		return false;
	}
}
