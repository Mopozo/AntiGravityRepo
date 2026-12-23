package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.head.HeadSkinModel;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

public class HeadPixelCanvasWidget extends AbstractWidget {
	public enum Tool {
		PENCIL("Pen"),
		ERASER("Eraser"),
		BUCKET("Fill"),
		EYEDROPPER("Pick");

		public final String label;

		Tool(String label) {
			this.label = label;
		}
	}

	private final HeadSkinModel model;
	private final IntConsumer onColorPicked;
	private final Runnable onModelEdited;

	private HeadSkinModel.Layer activeLayer = HeadSkinModel.Layer.BASE;
	private HeadSkinModel.Face activeFace = HeadSkinModel.Face.FRONT;
	private Tool activeTool = Tool.PENCIL;
	private int brushRgb = 0x5B8CFF;
	private boolean mirrorX = false;
	private boolean looseGrouping = false;
	private int looseTolerance = 26;
	private Integer highlightedGroupRgb = null;
	private int[] highlightSourceSnapshot = null;
	private boolean showLooseOverlay = true;
	private IntConsumer onLooseGroupPicked;
	private Runnable onBeforeCommitEdit;

	private boolean painting = false;
	private boolean strokeSnapshotTaken = false;
	private int lastCellX = -1;
	private int lastCellY = -1;

	public HeadPixelCanvasWidget(int x, int y, int width, int height,
	                             HeadSkinModel model,
	                             IntConsumer onColorPicked,
	                             Runnable onModelEdited) {
		super(x, y, width, height, Component.literal("Head Pixel Canvas"));
		this.model = model;
		this.onColorPicked = onColorPicked;
		this.onModelEdited = onModelEdited;
	}

	public void setActiveLayer(HeadSkinModel.Layer layer) {
		this.activeLayer = layer;
	}

	public void setActiveFace(HeadSkinModel.Face face) {
		this.activeFace = face;
	}

	public void setActiveTool(Tool tool) {
		this.activeTool = tool;
	}

	public void setBrushRgb(int brushRgb) {
		this.brushRgb = brushRgb & 0xFFFFFF;
	}

	public void setMirrorX(boolean mirrorX) {
		this.mirrorX = mirrorX;
	}

	public void setLooseState(boolean looseGrouping, int looseTolerance, Integer highlightedGroupRgb, int[] highlightSourceSnapshot) {
		setLooseState(looseGrouping, looseTolerance, highlightedGroupRgb, highlightSourceSnapshot, true);
	}

	public void setLooseState(boolean looseGrouping, int looseTolerance, Integer highlightedGroupRgb,
	                          int[] highlightSourceSnapshot, boolean showLooseOverlay) {
		this.looseGrouping = looseGrouping;
		this.looseTolerance = Math.clamp(looseTolerance, 0, 100);
		this.highlightedGroupRgb = highlightedGroupRgb == null ? null : (highlightedGroupRgb & 0xFFFFFF);
		this.highlightSourceSnapshot = highlightSourceSnapshot;
		this.showLooseOverlay = showLooseOverlay;
	}

	public void setOnLooseGroupPicked(IntConsumer onLooseGroupPicked) {
		this.onLooseGroupPicked = onLooseGroupPicked;
	}

	public void setOnBeforeCommitEdit(Runnable onBeforeCommitEdit) {
		this.onBeforeCommitEdit = onBeforeCommitEdit;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		int side = Math.min(w, h);
		int gridSize = Math.max(8, (side - 4) / 8) * 8;
		int gx = x + (w - gridSize) / 2;
		int gy = y + (h - gridSize) / 2;
		int cell = gridSize / 8;

		g.fill(x, y, x + w, y + h, 0xDD0E1017);
		g.outline(x, y, w, h, StudioThemeRenderer.borderSubtle());

		int hoverCx = -1;
		int hoverCy = -1;
		if (mouseX >= gx && mouseX < gx + gridSize && mouseY >= gy && mouseY < gy + gridSize) {
			hoverCx = (mouseX - gx) / cell;
			hoverCy = (mouseY - gy) / cell;
		}

		int selectFillColor = StudioThemeRenderer.pixelSelectColor();

		for (int py = 0; py < 8; py++) {
			for (int px = 0; px < 8; px++) {
				int cx = gx + px * cell;
				int cy = gy + py * cell;

				// Checkerboard background for transparency
				int bg = ((px + py) & 1) == 0 ? 0xFF1A1E29 : 0xFF222736;
				g.fill(cx, cy, cx + cell, cy + cell, bg);

				if (activeLayer == HeadSkinModel.Layer.HAT) {
					int baseArgb = model.getFacePixel(HeadSkinModel.Layer.BASE, activeFace, px, py);
					if ((baseArgb & 0xFF000000) != 0) {
						int dimBase = (0x55 << 24) | (baseArgb & 0x00FFFFFF);
						g.fill(cx, cy, cx + cell, cy + cell, dimBase);
					}
				} else if (activeLayer == HeadSkinModel.Layer.BOTH) {
					int baseArgb = model.getFacePixel(HeadSkinModel.Layer.BASE, activeFace, px, py);
					if ((baseArgb & 0xFF000000) != 0) {
						g.fill(cx, cy, cx + cell, cy + cell, baseArgb);
					}
				}

				int argb = activeLayer == HeadSkinModel.Layer.BOTH
						? model.getFacePixel(HeadSkinModel.Layer.HAT, activeFace, px, py)
						: model.getFacePixel(activeLayer, activeFace, px, py);
				if ((argb & 0xFF000000) != 0) {
					g.fill(cx, cy, cx + cell, cy + cell, argb);
				}

				if (looseGrouping && highlightedGroupRgb != null && showLooseOverlay) {
					int checkArgb = activeLayer == HeadSkinModel.Layer.BOTH
							? model.getFacePixel(HeadSkinModel.Layer.BOTH, activeFace, px, py)
							: argb;
					if (highlightSourceSnapshot != null && highlightSourceSnapshot.length == 64 * 64) {
						if (activeLayer == HeadSkinModel.Layer.BOTH) {
							int hu = activeFace.u(HeadSkinModel.Layer.HAT) + px;
							int hv = activeFace.v(HeadSkinModel.Layer.HAT) + py;
							int hSnap = highlightSourceSnapshot[hv * 64 + hu];
							if ((hSnap & 0xFF000000) != 0) {
								checkArgb = hSnap;
							} else {
								int bu = activeFace.u(HeadSkinModel.Layer.BASE) + px;
								int bv = activeFace.v(HeadSkinModel.Layer.BASE) + py;
								checkArgb = highlightSourceSnapshot[bv * 64 + bu];
							}
						} else {
							int su = activeFace.u(activeLayer) + px;
							int sv = activeFace.v(activeLayer) + py;
							checkArgb = highlightSourceSnapshot[sv * 64 + su];
						}
					}
					if ((checkArgb & 0xFF000000) != 0
							&& HeadSkinModel.isColorMatch(checkArgb & 0xFFFFFF, highlightedGroupRgb, looseTolerance)) {
						g.fill(cx, cy, cx + cell, cy + cell, selectFillColor);
					}
				}

				g.outline(cx, cy, cell, cell, 0x33000000);
			}
		}

		if (mirrorX) {
			int midX = gx + gridSize / 2;
			g.verticalLine(midX, gy, gy + gridSize - 1, StudioThemeConfig.get().getAccentArgb(0.5f, 180));
		}

		if (hoverCx >= 0 && hoverCy >= 0) {
			int hx = gx + hoverCx * cell;
			int hy = gy + hoverCy * cell;
			g.outline(hx, hy, cell, cell, 0xFFFFFFFF);
			if (mirrorX) {
				int mx = gx + (7 - hoverCx) * cell;
				g.outline(mx, hy, cell, cell, 0x88FFFFFF);
			}
			Font font = Minecraft.getInstance().font;
			int hoveredArgb = model.getFacePixel(activeLayer, activeFace, hoverCx, hoverCy);
			boolean inGroup = false;
			if (looseGrouping && highlightedGroupRgb != null) {
				int checkArgb = hoveredArgb;
				if (highlightSourceSnapshot != null && highlightSourceSnapshot.length == 64 * 64) {
					if (activeLayer == HeadSkinModel.Layer.BOTH) {
						int hu = activeFace.u(HeadSkinModel.Layer.HAT) + hoverCx;
						int hv = activeFace.v(HeadSkinModel.Layer.HAT) + hoverCy;
						int hSnap = highlightSourceSnapshot[hv * 64 + hu];
						if ((hSnap & 0xFF000000) != 0) {
							checkArgb = hSnap;
						} else {
							int bu = activeFace.u(HeadSkinModel.Layer.BASE) + hoverCx;
							int bv = activeFace.v(HeadSkinModel.Layer.BASE) + hoverCy;
							checkArgb = highlightSourceSnapshot[bv * 64 + bu];
						}
					} else {
						int su = activeFace.u(activeLayer) + hoverCx;
						int sv = activeFace.v(activeLayer) + hoverCy;
						checkArgb = highlightSourceSnapshot[sv * 64 + su];
					}
				}
				inGroup = (checkArgb & 0xFF000000) != 0
						&& HeadSkinModel.isColorMatch(checkArgb & 0xFFFFFF, highlightedGroupRgb, looseTolerance);
			}
			String groupTag = "";
			if (looseGrouping) {
				if (inGroup) {
					groupTag = " [In Group]";
				} else if ((hoveredArgb & 0xFF000000) != 0) {
					groupTag = " [Click to Group]";
				}
			}
			String info = activeLayer.label + " " + activeFace.label + " (" + hoverCx + "," + hoverCy + ")"
					+ ((hoveredArgb & 0xFF000000) == 0 ? " [Transparent]" : String.format(" #%06X", hoveredArgb & 0xFFFFFF))
					+ groupTag;
			g.setTooltipForNextFrame(font, Component.literal(info),
					StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	private int[] cellAt(double mouseX, double mouseY) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		int side = Math.min(w, h);
		int gridSize = Math.max(8, (side - 4) / 8) * 8;
		int gx = x + (w - gridSize) / 2;
		int gy = y + (h - gridSize) / 2;
		int cell = gridSize / 8;

		if (mouseX < gx || mouseX >= gx + gridSize || mouseY < gy || mouseY >= gy + gridSize) {
			return null;
		}
		int px = Math.clamp((int) ((mouseX - gx) / cell), 0, 7);
		int py = Math.clamp((int) ((mouseY - gy) / cell), 0, 7);
		return new int[]{px, py};
	}

	private void pickAt(int px, int py) {
		int picked = model.getFacePixel(activeLayer, activeFace, px, py);
		if ((picked & 0xFF000000) == 0 && activeLayer == HeadSkinModel.Layer.HAT) {
			picked = model.getFacePixel(HeadSkinModel.Layer.BASE, activeFace, px, py);
		}
		if ((picked & 0xFF000000) != 0 && onColorPicked != null) {
			onColorPicked.accept(picked & 0xFFFFFF);
		}
	}

	private void applyStrokeSegment(int x0, int y0, int x1, int y1) {
		boolean eraser = activeTool == Tool.ERASER;
		int dx = Math.abs(x1 - x0);
		int dy = Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int err = dx - dy;

		int cx = x0;
		int cy = y0;
		boolean anyChanged = false;
		while (true) {
			if (!strokeSnapshotTaken) {
				if (onBeforeCommitEdit != null) {
					onBeforeCommitEdit.run();
				}
				model.pushUndoSnapshot();
				strokeSnapshotTaken = true;
			}
			if (model.paintPixel(activeLayer, activeFace, cx, cy, brushRgb, eraser, mirrorX)) {
				anyChanged = true;
			}
			if (cx == x1 && cy == y1) break;
			int e2 = 2 * err;
			if (e2 > -dy) {
				err -= dy;
				cx += sx;
			}
			if (e2 < dx) {
				err += dx;
				cy += sy;
			}
		}
		if (anyChanged && onModelEdited != null) {
			onModelEdited.run();
		}
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT || info.button() == InputConstants.MOUSE_BUTTON_RIGHT;
	}

	private void pickLooseAt(int px, int py) {
		int picked = model.getFacePixel(activeLayer, activeFace, px, py);
		if ((picked & 0xFF000000) == 0 && activeLayer == HeadSkinModel.Layer.HAT) {
			picked = model.getFacePixel(HeadSkinModel.Layer.BASE, activeFace, px, py);
		}
		if ((picked & 0xFF000000) != 0) {
			if (onLooseGroupPicked != null) {
				onLooseGroupPicked.accept(picked & 0xFFFFFF);
			} else if (onColorPicked != null) {
				onColorPicked.accept(picked & 0xFFFFFF);
			}
		}
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		int[] cell = cellAt(event.x(), event.y());
		if (cell == null) return;

		if (looseGrouping) {
			pickLooseAt(cell[0], cell[1]);
			return;
		}

		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT || activeTool == Tool.EYEDROPPER) {
			pickAt(cell[0], cell[1]);
			return;
		}

		if (activeTool == Tool.BUCKET) {
			if (onBeforeCommitEdit != null) {
				onBeforeCommitEdit.run();
			}
			boolean filled = looseGrouping
					? model.looseFloodFill(activeLayer, activeFace, cell[0], cell[1], brushRgb, looseTolerance)
					: model.floodFill(activeLayer, activeFace, cell[0], cell[1], brushRgb, false);
			if (filled && onModelEdited != null) {
				onModelEdited.run();
			}
			return;
		}

		painting = true;
		strokeSnapshotTaken = false;
		lastCellX = cell[0];
		lastCellY = cell[1];
		applyStrokeSegment(lastCellX, lastCellY, cell[0], cell[1]);
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (!painting || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return;
		int[] cell = cellAt(event.x(), event.y());
		if (cell == null) return;
		if (cell[0] != lastCellX || cell[1] != lastCellY) {
			applyStrokeSegment(lastCellX, lastCellY, cell[0], cell[1]);
			lastCellX = cell[0];
			lastCellY = cell[1];
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		painting = false;
		strokeSnapshotTaken = false;
		lastCellX = -1;
		lastCellY = -1;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
