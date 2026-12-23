package com.mopo.essentials.client.feature.cratestudio;

import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.AnimationData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.KeyframeData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelData;
import com.mopo.essentials.client.feature.cratestudio.CrateStudioModels.ModelPartData;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GPU-accelerated Blockbench-style 3D viewport for Display Entity crate models.
 * Renders textured/shaded solid block quads, items, text badges, ground grid,
 * interactive Move/Scale/Rotate 3D gizmos, click-to-select picking, and live
 * keyframe animation playback.
 */
public final class Model3DPreviewCanvas {
	private static final int[][] FACE_VERTS = {
			{0, 1, 2, 3}, // bottom (-Y)
			{4, 7, 6, 5}, // top (+Y)
			{3, 2, 6, 7}, // front (+Z)
			{1, 0, 4, 5}, // back (-Z)
			{0, 3, 7, 4}, // left (-X)
			{2, 1, 5, 6}  // right (+X)
	};
	private static final float[] FACE_SHADE = {
			0.55f, 1.00f, 0.88f, 0.82f, 0.72f, 0.78f
	};
	private static final int[][] EDGES = {
			{0, 1}, {1, 2}, {2, 3}, {3, 0},
			{4, 5}, {5, 6}, {6, 7}, {7, 4},
			{0, 4}, {1, 5}, {2, 6}, {3, 7}
	};

	private static final Map<String, TextureAtlasSprite> SPRITE_CACHE = new HashMap<>();
	private static final Map<String, ItemStack> ITEM_CACHE = new HashMap<>();

	public record ColoredQuadState(
			RenderPipeline pipeline,
			TextureSetup textureSetup,
			Matrix3x2f pose,
			float x0, float y0,
			float x1, float y1,
			float x2, float y2,
			float x3, float y3,
			int color,
			ScreenRectangle scissorArea,
			ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer vc) {
			vc.addVertexWith2DPose(pose, x0, y0).setColor(color);
			vc.addVertexWith2DPose(pose, x1, y1).setColor(color);
			vc.addVertexWith2DPose(pose, x2, y2).setColor(color);
			vc.addVertexWith2DPose(pose, x3, y3).setColor(color);
		}
	}

	public record TexturedQuadState(
			RenderPipeline pipeline,
			TextureSetup textureSetup,
			Matrix3x2f pose,
			float x0, float y0, float u0, float v0,
			float x1, float y1, float u1, float v1,
			float x2, float y2, float u2, float v2,
			float x3, float y3, float u3, float v3,
			int color,
			ScreenRectangle scissorArea,
			ScreenRectangle bounds
	) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer vc) {
			vc.addVertexWith2DPose(pose, x0, y0).setUv(u0, v0).setColor(color);
			vc.addVertexWith2DPose(pose, x1, y1).setUv(u1, v1).setColor(color);
			vc.addVertexWith2DPose(pose, x2, y2).setUv(u2, v2).setColor(color);
			vc.addVertexWith2DPose(pose, x3, y3).setUv(u3, v3).setColor(color);
		}
	}

	private record RenderItem(double depth, Runnable draw) {
	}

	private record PartHitFace(int partIndex, float[] sx, float[] sy, double depth) {
	}

	public record RenderOptions(
			boolean showModel,
			boolean showGizmo,
			boolean showHologram,
			AnimationData animation,
			float animTick,
			boolean showRewardReveal,
			List<ParticlePreviewSimulator.SimParticle> particles,
			String hudLeft,
			int hudLeftColor,
			String hudRight,
			int hudRightColor,
			String helpText
	) {
		public static RenderOptions modelStudio(CrateStudioState state) {
			String snapStr = state.gridSnap <= 0.0 ? "Free" : (Math.abs(state.gridSnap - 0.0625) < 0.001 ? "1/16"
					: (Math.abs(state.gridSnap - 0.125) < 0.001 ? "1/8" : String.valueOf(state.gridSnap)));
			String hud = state.gizmoTool + "  |  Snap: " + snapStr;
			int col = StudioThemeRenderer.textPrimary();
			if (state.animPreviewPlaying) {
				int dur = Math.max(10, state.activeAnimation.durationTicks);
				hud = "ANIM " + Math.round(state.animPreviewTick) + "/" + dur + "t";
				col = 0xFFFFD166;
			}
			return new RenderOptions(
					true,
					!state.animPreviewPlaying,
					false,
					state.animPreviewPlaying ? state.activeAnimation : null,
					state.animPreviewTick,
					false,
					null,
					hud,
					col,
					null,
					0xFFFFFFFF,
					"L:Select/Gizmo R:Orbit Sh:Pan"
			);
		}
	}

	private record GizmoHandle(String axis, float sx0, float sy0, float sx1, float sy1, float ux, float uy, float pxPerUnit, List<float[]> ringPts) {
	}

	private final List<PartHitFace> hitFaces = new ArrayList<>();
	private final List<GizmoHandle> gizmoHandles = new ArrayList<>();
	private String activeGizmoAxis = null;
	private String hoveredGizmoAxis = null;
	private String dragDeltaBadge = null;

	public void setActiveGizmoAxis(String axis, String badge) {
		this.activeGizmoAxis = axis;
		this.dragDeltaBadge = badge;
	}

	public String getActiveGizmoAxis() {
		return activeGizmoAxis;
	}

	public static void clearCaches() {
		SPRITE_CACHE.clear();
		ITEM_CACHE.clear();
	}

	public void render(GuiGraphicsExtractor g, Font font,
					   int x, int y, int w, int h,
					   CrateStudioState state, int mouseX, int mouseY) {
		render(g, font, x, y, w, h, state, mouseX, mouseY, RenderOptions.modelStudio(state));
	}

	public void render(GuiGraphicsExtractor g, Font font,
					   int x, int y, int w, int h,
					   CrateStudioState state, int mouseX, int mouseY,
					   RenderOptions opts) {
		hitFaces.clear();
		gizmoHandles.clear();

		StudioThemeRenderer.drawPanel(g, x, y, w, h, 0xEE0D1119, 0x55FFFFFF);

		// Subtle viewport gradient background
		g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0x441B2335, 0x220A0D14);

		int cx = x + w / 2 + Math.round(state.previewPanX);
		int cy = y + (int) (h * 0.68f) + Math.round(state.previewPanY);
		float zoom = state.previewZoom;

		double yaw = Math.toRadians(state.previewYaw);
		double pitch = Math.toRadians(state.previewPitch);
		double cosY = Math.cos(yaw), sinY = Math.sin(yaw);
		double cosP = Math.cos(pitch), sinP = Math.sin(pitch);

		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle vpBounds = computeBounds(x, y, w, h, pose, scissor);

		// Ground grid (-2.0 .. 2.0)
		for (int i = -4; i <= 4; i++) {
			double v = i * 0.5;
			int col = (i == 0) ? 0x66FFFFFF : (Math.abs(i) == 1 ? 0x40FFFFFF : 0x22FFFFFF);
			drawLine3D(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP, v, 0, -2.0, v, 0, 2.0, col, 1.0f);
			drawLine3D(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP, -2.0, 0, v, 2.0, 0, v, col, 1.0f);
		}
		// Highlight central 1x1 crate footprint
		int footprintCol = (0x88 << 24) | (StudioThemeConfig.get().getAccentRgb(0.5f) & 0x00FFFFFF);
		drawLine3D(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP, -0.5, 0.002, -0.5, 0.5, 0.002, -0.5, footprintCol, 1.2f);
		drawLine3D(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP, 0.5, 0.002, -0.5, 0.5, 0.002, 0.5, footprintCol, 1.2f);
		drawLine3D(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP, 0.5, 0.002, 0.5, -0.5, 0.002, 0.5, footprintCol, 1.2f);
		drawLine3D(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP, -0.5, 0.002, 0.5, -0.5, 0.002, -0.5, footprintCol, 1.2f);

		// Texture atlas setup for real block textures
		TextureSetup blockTexSetup = null;
		try {
			TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
			blockTexSetup = TextureSetup.singleTexture(atlas.getTextureView(), atlas.getSampler());
		} catch (Throwable ignored) {
		}
		final TextureSetup finalTexSetup = blockTexSetup;

		ModelData model = opts.showModel() ? state.activeModel : null;
		AnimationData anim = opts.animation();
		float animTick = opts.animTick();

		List<RenderItem> renderables = new ArrayList<>();
		int accent = 0xFF000000 | StudioThemeConfig.get().getAccentRgb(0.5f);

		ModelPartData selectedTransformedPart = null;
		double modelPeakY = 1.45;

		if (model != null && model.baseBlockEnabled) {
			ModelPartData basePart = new ModelPartData();
			basePart.id = "base_block";
			basePart.name = "Base Block";
			basePart.type = "BLOCK_DISPLAY";
			basePart.material = (model.baseBlockMaterial == null || model.baseBlockMaterial.isBlank()) ? "CHEST" : model.baseBlockMaterial;
			basePart.x = 0.0;
			basePart.y = 0.0;
			basePart.z = 0.0;
			basePart.scaleX = 1.0;
			basePart.scaleY = 1.0;
			basePart.scaleZ = 1.0;
			ModelPartData effBase = (anim != null && model.animateBaseBlock) ? evalAnimatedPart(basePart, anim, animTick) : basePart;
			double effBaseTop = effBase.y + Math.max(0.0, effBase.scaleY);
			if (effBaseTop > modelPeakY) modelPeakY = effBaseTop;

			double hx = Math.max(0.02, effBase.scaleX * 0.5);
			double hy = Math.max(0.02, effBase.scaleY);
			double hz = Math.max(0.02, effBase.scaleZ * 0.5);
			Quaternionf q = new Quaternionf().rotateXYZ(
					(float) Math.toRadians(effBase.rotX),
					(float) Math.toRadians(effBase.rotY),
					(float) Math.toRadians(effBase.rotZ)
			);
			double[][] local = {
					{-hx, 0, -hz}, {hx, 0, -hz}, {hx, 0, hz}, {-hx, 0, hz},
					{-hx, hy, -hz}, {hx, hy, -hz}, {hx, hy, hz}, {-hx, hy, hz}
			};
			float[] sx = new float[8];
			float[] sy = new float[8];
			double[] sd = new double[8];
			Vector3f tmp = new Vector3f();
			for (int v = 0; v < 8; v++) {
				tmp.set((float) local[v][0], (float) local[v][1], (float) local[v][2]).rotate(q);
				double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP,
						tmp.x + effBase.x, tmp.y + effBase.y, tmp.z + effBase.z);
				sx[v] = (float) pt[0];
				sy[v] = (float) pt[1];
				sd[v] = pt[2];
			}
			TextureAtlasSprite sprite = finalTexSetup != null ? resolveBlockSprite(effBase.material) : null;
			int baseTint = parseBlockTint(effBase.material, effBase);
			for (int f = 0; f < 6; f++) {
				int[] fv = FACE_VERTS[f];
				int i0 = fv[0], i1 = fv[1], i2 = fv[2], i3 = fv[3];
				double avgDepth = (sd[i0] + sd[i1] + sd[i2] + sd[i3]) * 0.25;
				float shade = FACE_SHADE[f];
				int faceColor = (sprite != null) ? shadeColor(0xFFFFFFFF, shade) : shadeColor(baseTint, shade);
				final float fx0 = sx[i0], fy0 = sy[i0];
				final float fx1 = sx[i1], fy1 = sy[i1];
				final float fx2 = sx[i2], fy2 = sy[i2];
				final float fx3 = sx[i3], fy3 = sy[i3];
				if (sprite != null && finalTexSetup != null) {
					final float u0 = sprite.getU0(), v0 = sprite.getV0();
					final float u1 = sprite.getU1(), v1 = sprite.getV1();
					renderables.add(new RenderItem(avgDepth, () -> g.guiRenderState.addGuiElement(
							new TexturedQuadState(
									RenderPipelines.GUI_TEXTURED, finalTexSetup, pose,
									fx0, fy0, u0, v1,
									fx1, fy1, u1, v1,
									fx2, fy2, u1, v0,
									fx3, fy3, u0, v0,
									faceColor, scissor, vpBounds
							)
					)));
				} else {
					renderables.add(new RenderItem(avgDepth, () -> g.guiRenderState.addGuiElement(
							new ColoredQuadState(
									RenderPipelines.GUI, TextureSetup.noTexture(), pose,
									fx0, fy0, fx1, fy1, fx2, fy2, fx3, fy3,
									faceColor, scissor, vpBounds
							)
					)));
				}
			}
			if (opts.showGizmo()) {
				double minDepth = sd[0];
				for (int v = 1; v < 8; v++) minDepth = Math.min(minDepth, sd[v]);
				renderables.add(new RenderItem(minDepth - 0.1, () -> {
					for (int[] e : EDGES) {
						drawThickLine(g, pose, scissor, vpBounds, sx[e[0]], sy[e[0]], sx[e[1]], sy[e[1]], 0x9938BDF8, 1.0f);
					}
				}));
			}
		}

		if (model != null && model.parts != null) {
			for (int i = 0; i < model.parts.size(); i++) {
				ModelPartData p = model.parts.get(i);
				if (p == null) continue;
				if (state.hiddenPartIds.contains(CrateStudioState.key(p.id))) continue;

				boolean sel = opts.showGizmo() && (i == state.selectedPartIndex);
				boolean locked = state.lockedPartIds.contains(CrateStudioState.key(p.id));
				ModelPartData eff = (anim != null) ? evalAnimatedPart(p, anim, animTick) : p;
				if (sel) selectedTransformedPart = eff;
				double effTop = eff.y + Math.max(0.0, eff.scaleY);
				if (effTop > modelPeakY) modelPeakY = effTop;

				String type = eff.type == null ? "BLOCK_DISPLAY" : eff.type.toUpperCase(Locale.ROOT);
				if ("ITEM_DISPLAY".equals(type)) {
					double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, eff.x, eff.y, eff.z);
					double depth = pt[2];
					final int idx = i;
					final float ix = (float) pt[0];
					final float iy = (float) pt[1];
					final float persp = (float) pt[3];
					final ModelPartData partRef = eff;
					if (!locked) {
						float r = Math.max(10f, (float) (Math.max(partRef.scaleX, partRef.scaleY) * persp * 0.48));
						hitFaces.add(new PartHitFace(idx, new float[]{ix - r, ix + r, ix + r, ix - r}, new float[]{iy - r, iy - r, iy + r, iy + r}, depth));
					}
					renderables.add(new RenderItem(depth, () -> {
						float r = Math.max(8f, (float) (Math.max(partRef.scaleX, partRef.scaleY) * persp * 0.36));
						int glowCol = sel ? accent : parsePartColor(partRef, 0xFFE879F9);
						// Subtle diamond backdrop / glow frame
						drawThickLine(g, pose, scissor, vpBounds, ix, iy - r, ix + r, iy, glowCol, sel ? 1.8f : 1.0f);
						drawThickLine(g, pose, scissor, vpBounds, ix + r, iy, ix, iy + r, glowCol, sel ? 1.8f : 1.0f);
						drawThickLine(g, pose, scissor, vpBounds, ix, iy + r, ix - r, iy, glowCol, sel ? 1.8f : 1.0f);
						drawThickLine(g, pose, scissor, vpBounds, ix - r, iy, ix, iy - r, glowCol, sel ? 1.8f : 1.0f);
						ItemStack stack = resolveItemStack(partRef.material);
						if (!stack.isEmpty()) {
							float itemScale = Math.clamp(r / 9.5f, 0.55f, 2.6f);
							g.pose().pushMatrix();
							g.pose().translate(ix, iy);
							g.pose().scale(itemScale, itemScale);
							g.item(stack, -8, -8);
							g.pose().popMatrix();
						}
					}));
				} else if ("TEXT_DISPLAY".equals(type)) {
					double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, eff.x, eff.y, eff.z);
					double depth = pt[2];
					String label = (eff.text == null || eff.text.isBlank()) ? eff.id : eff.text;
					if (label.length() > 16) label = label.substring(0, 15) + "..";
					final String fLabel = label;
					final int tx = (int) Math.round(pt[0]);
					final int ty = (int) Math.round(pt[1]);
					final int tw = font.width(fLabel) + 8;
					if (!locked) {
						hitFaces.add(new PartHitFace(i,
								new float[]{tx - tw / 2f, tx + tw / 2f, tx + tw / 2f, tx - tw / 2f},
								new float[]{ty - 6, ty - 6, ty + 6, ty + 6}, depth));
					}
					renderables.add(new RenderItem(depth, () -> {
						g.fill(tx - tw / 2, ty - 6, tx + tw / 2, ty + 6, 0xCC111827);
						g.outline(tx - tw / 2, ty - 6, tw, 12, sel ? accent : 0xFF38BDF8);
						g.centeredText(font, fLabel, tx, ty - 4, 0xFFFFFFFF);
					}));
				} else {
					// BLOCK_DISPLAY: 3D textured/shaded cube
					double hx = Math.max(0.02, eff.scaleX * 0.5);
					double hy = Math.max(0.02, eff.scaleY);
					double hz = Math.max(0.02, eff.scaleZ * 0.5);

					Quaternionf q = new Quaternionf().rotateXYZ(
							(float) Math.toRadians(eff.rotX),
							(float) Math.toRadians(eff.rotY),
							(float) Math.toRadians(eff.rotZ)
					);
					double[][] local = {
							{-hx, 0, -hz}, {hx, 0, -hz}, {hx, 0, hz}, {-hx, 0, hz},
							{-hx, hy, -hz}, {hx, hy, -hz}, {hx, hy, hz}, {-hx, hy, hz}
					};
					float[] sx = new float[8];
					float[] sy = new float[8];
					double[] sd = new double[8];
					Vector3f tmp = new Vector3f();
					for (int v = 0; v < 8; v++) {
						tmp.set((float) local[v][0], (float) local[v][1], (float) local[v][2]).rotate(q);
						double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP,
								tmp.x + eff.x, tmp.y + eff.y, tmp.z + eff.z);
						sx[v] = (float) pt[0];
						sy[v] = (float) pt[1];
						sd[v] = pt[2];
					}

					TextureAtlasSprite sprite = finalTexSetup != null ? resolveBlockSprite(eff.material) : null;
					int baseTint = parseBlockTint(eff.material, eff);
					boolean emissive = eff.glowing;

					for (int f = 0; f < 6; f++) {
						int[] fv = FACE_VERTS[f];
						int i0 = fv[0], i1 = fv[1], i2 = fv[2], i3 = fv[3];
						double avgDepth = (sd[i0] + sd[i1] + sd[i2] + sd[i3]) * 0.25;
						float shade = emissive ? Math.min(1.0f, FACE_SHADE[f] + 0.22f) : FACE_SHADE[f];
						int faceColor = (sprite != null) ? shadeColor(0xFFFFFFFF, shade) : shadeColor(baseTint, shade);

						// Record hit face for clicking (front faces prioritized by depth)
						if (!locked) {
							hitFaces.add(new PartHitFace(i,
									new float[]{sx[i0], sx[i1], sx[i2], sx[i3]},
									new float[]{sy[i0], sy[i1], sy[i2], sy[i3]},
									avgDepth));
						}

						final float fx0 = sx[i0], fy0 = sy[i0];
						final float fx1 = sx[i1], fy1 = sy[i1];
						final float fx2 = sx[i2], fy2 = sy[i2];
						final float fx3 = sx[i3], fy3 = sy[i3];
						if (sprite != null && finalTexSetup != null) {
							final float u0 = sprite.getU0(), v0 = sprite.getV0();
							final float u1 = sprite.getU1(), v1 = sprite.getV1();
							renderables.add(new RenderItem(avgDepth, () -> g.guiRenderState.addGuiElement(
									new TexturedQuadState(
											RenderPipelines.GUI_TEXTURED, finalTexSetup, pose,
											fx0, fy0, u0, v1,
											fx1, fy1, u1, v1,
											fx2, fy2, u1, v0,
											fx3, fy3, u0, v0,
											faceColor, scissor, vpBounds
									)
							)));
						} else {
							renderables.add(new RenderItem(avgDepth, () -> g.guiRenderState.addGuiElement(
									new ColoredQuadState(
											RenderPipelines.GUI, TextureSetup.noTexture(), pose,
											fx0, fy0, fx1, fy1, fx2, fy2, fx3, fy3,
											faceColor, scissor, vpBounds
									)
							)));
						}
					}

					// Selection highlight wireframe drawn slightly on top
					if (sel) {
						double minDepth = sd[0];
						for (int v = 1; v < 8; v++) minDepth = Math.min(minDepth, sd[v]);
						renderables.add(new RenderItem(minDepth - 0.15, () -> {
							for (int[] e : EDGES) {
								drawThickLine(g, pose, scissor, vpBounds, sx[e[0]], sy[e[0]], sx[e[1]], sy[e[1]], accent, 1.5f);
							}
						}));
					}
				}
			}
		}

		// Hologram readability preview (hidden during active reward reveal so they never overlap)
		boolean showingReward = opts.showRewardReveal() && anim != null && animTick >= anim.revealTick;
		if (opts.showHologram() && !showingReward) {
			double holoY = state.selectedCrate != null ? state.selectedCrate.hologramOffsetY : 2.55;
			List<String> lines = (state.selectedCrate != null && state.selectedCrate.hologramLines != null && !state.selectedCrate.hologramLines.isEmpty())
					? state.selectedCrate.hologramLines
					: List.of("CRATE PREVIEW", "Right-Click to Open");
			double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, 0, holoY, 0);
			final int hx = (int) Math.round(pt[0]);
			final int hy = (int) Math.round(pt[1]);
			final List<String> cleanLines = new ArrayList<>(Math.min(3, lines.size()));
			for (int i = 0; i < Math.min(3, lines.size()); i++) {
				String s = lines.get(i).replaceAll("<[^>]+>", "").trim();
				if (!s.isEmpty()) cleanLines.add(s);
			}
			if (!cleanLines.isEmpty()) {
				renderables.add(new RenderItem(pt[2], () -> {
					int maxW = 0;
					for (String line : cleanLines) {
						maxW = Math.max(maxW, font.width(line));
					}
					int bw = maxW + 10;
					int bh = cleanLines.size() * 10 + 4;
					int top = hy - bh / 2;
					g.fill(hx - bw / 2, top, hx + bw / 2, top + bh, 0x88000000);
					for (int i = 0; i < cleanLines.size(); i++) {
						int col = (i == 0) ? 0xFFFFD166 : (i == 1 ? 0xFFE2E8F0 : 0xFF94A3B8);
						g.centeredText(font, cleanLines.get(i), hx, top + 2 + i * 10, col);
					}
				}));
			}
		}

		// Dynamic non-overlapping reward reveal popup preview
		if (showingReward) {
			double rewardY = Math.max(1.95, Math.min(3.6, modelPeakY + 0.45)) + Math.sin(animTick * 0.2) * 0.08;
			double[] rPt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, 0, rewardY, 0);
			double[] lPt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, 0, rewardY + 0.58, 0);
			String mat = "DIAMOND";
			String label = "Reward Reveal";
			int glowCol = 0xFFFFD166;
			if (state.selectedCrate != null && state.selectedCrate.rewards != null && !state.selectedCrate.rewards.isEmpty()) {
				var r0 = state.selectedCrate.rewards.get(0);
				if (r0 != null) {
					if (r0.material != null && !r0.material.isBlank()) mat = r0.material;
					if (r0.displayName != null && !r0.displayName.isBlank()) {
						label = r0.displayName.replaceAll("<[^>]+>", "").trim() + " x" + Math.max(1, r0.amount);
					}
					glowCol = parseHexArgb(r0.rarityColor, 0xFFFFD166);
				}
			}
			final String fMat = mat;
			final String fLabel = label;
			final int fGlow = glowCol;
			final float rx = (float) rPt[0];
			final float ry = (float) rPt[1];
			final float rScale = Math.clamp((float) rPt[3] * 0.022f, 0.7f, 1.8f);
			renderables.add(new RenderItem(rPt[2], () -> {
				float rad = 10f * rScale;
				drawThickLine(g, pose, scissor, vpBounds, rx, ry - rad, rx + rad, ry, fGlow, 1.5f);
				drawThickLine(g, pose, scissor, vpBounds, rx + rad, ry, rx, ry + rad, fGlow, 1.5f);
				drawThickLine(g, pose, scissor, vpBounds, rx, ry + rad, rx - rad, ry, fGlow, 1.5f);
				drawThickLine(g, pose, scissor, vpBounds, rx - rad, ry, rx, ry - rad, fGlow, 1.5f);
				ItemStack stack = resolveItemStack(fMat);
				if (!stack.isEmpty()) {
					g.pose().pushMatrix();
					g.pose().translate(rx, ry);
					g.pose().scale(rScale, rScale);
					g.item(stack, -8, -8);
					g.pose().popMatrix();
				}
			}));
			final int lx = (int) Math.round(lPt[0]);
			final int ly = (int) Math.round(lPt[1]);
			renderables.add(new RenderItem(lPt[2], () -> {
				int lw = font.width(fLabel) + 8;
				g.fill(lx - lw / 2, ly - 6, lx + lw / 2, ly + 6, 0xAA0A0E17);
				g.centeredText(font, fLabel, lx, ly - 4, fGlow);
			}));
		}

		// Live depth-sorted 3D simulated particles
		if (opts.particles() != null && !opts.particles().isEmpty()) {
			for (ParticlePreviewSimulator.SimParticle sp : opts.particles()) {
				double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, sp.x, sp.y, sp.z);
				float lifeFrac = Math.clamp((float) sp.age / Math.max(1, sp.maxAge), 0f, 1f);
				float alpha = Math.max(0.08f, 1.0f - lifeFrac * 0.9f);
				int a = Math.round(alpha * 255f);
				int rgb = lerpRgb(sp.startRgb, sp.endRgb, lifeFrac);
				int col = (a << 24) | rgb;
				int coreCol = (Math.min(255, Math.round(alpha * 220f)) << 24) | 0xFFFFFF;
				float pr = Math.clamp((float) (sp.size * pt[3] * 0.085f), 1.4f, 8.5f);
				final float pxf = (float) pt[0];
				final float pyf = (float) pt[1];
				final boolean diamond = sp.diamondShape;
				renderables.add(new RenderItem(pt[2], () -> {
					if (diamond) {
						float dr = pr * 1.15f;
						g.guiRenderState.addGuiElement(new ColoredQuadState(
								RenderPipelines.GUI, TextureSetup.noTexture(), pose,
								pxf, pyf - dr,
								pxf - dr, pyf,
								pxf, pyf + dr,
								pxf + dr, pyf,
								col, scissor, vpBounds
						));
						float cr = pr * 0.42f;
						g.guiRenderState.addGuiElement(new ColoredQuadState(
								RenderPipelines.GUI, TextureSetup.noTexture(), pose,
								pxf, pyf - cr,
								pxf - cr, pyf,
								pxf, pyf + cr,
								pxf + cr, pyf,
								coreCol, scissor, vpBounds
						));
					} else {
						g.guiRenderState.addGuiElement(new ColoredQuadState(
								RenderPipelines.GUI, TextureSetup.noTexture(), pose,
								pxf - pr, pyf - pr,
								pxf - pr, pyf + pr,
								pxf + pr, pyf + pr,
								pxf + pr, pyf - pr,
								col, scissor, vpBounds
						));
					}
				}));
			}
		}

		// Sort back-to-front (largest depth first)
		renderables.sort(Comparator.comparingDouble(RenderItem::depth).reversed());
		for (RenderItem ri : renderables) {
			ri.draw().run();
		}

		// Interactive 3D transform gizmo on selected part
		if (opts.showGizmo() && selectedTransformedPart != null && !state.animPreviewPlaying) {
			renderGizmo(g, pose, scissor, vpBounds, cx, cy, zoom, cosY, sinY, cosP, sinP,
					selectedTransformedPart, state.gizmoTool, mouseX, mouseY);
		}

		// Small origin compass in bottom-left of viewport
		int compX = x + 28;
		int compY = y + h - 32;
		drawCompassLine(g, pose, scissor, vpBounds, compX, compY, cosY, sinY, cosP, sinP, 1, 0, 0, 0xFFFF5555);
		drawCompassLine(g, pose, scissor, vpBounds, compX, compY, cosY, sinY, cosP, sinP, 0, 1, 0, 0xFF4ADE80);
		drawCompassLine(g, pose, scissor, vpBounds, compX, compY, cosY, sinY, cosP, sinP, 0, 0, 1, 0xFF38BDF8);

		g.disableScissor();

		// Viewport HUD text (left & optional right performance badge)
		if (opts.hudLeft() != null && !opts.hudLeft().isEmpty()) {
			g.fill(x + 5, y + 5, x + 10 + font.width(opts.hudLeft()) + 4, y + 17, 0xAA0A0E17);
			g.text(font, opts.hudLeft(), x + 9, y + 7, opts.hudLeftColor(), false);
		}
		if (opts.hudRight() != null && !opts.hudRight().isEmpty()) {
			int rw = font.width(opts.hudRight()) + 8;
			int rx = x + w - rw - 5;
			g.fill(rx, y + 5, rx + rw, y + 17, 0xBB0A0E17);
			g.outline(rx, y + 5, rw, 12, (0x88 << 24) | (opts.hudRightColor() & 0x00FFFFFF));
			g.text(font, opts.hudRight(), rx + 4, y + 7, opts.hudRightColor(), false);
		}

		if (dragDeltaBadge != null) {
			int bw = font.width(dragDeltaBadge) + 8;
			int bx = x + (w - bw) / 2;
			g.fill(bx, y + 5, bx + bw, y + 17, 0xDD111827);
			g.outline(bx, y + 5, bw, 12, 0xFFFFE066);
			g.centeredText(font, dragDeltaBadge, bx + bw / 2, y + 7, 0xFFFFE066);
		}

		String camInfo = "Y:" + Math.round(state.previewYaw) + " P:" + Math.round(state.previewPitch) + " Z:" + Math.round(state.previewZoom);
		g.text(font, camInfo, x + 6, y + h - 11, StudioThemeRenderer.textMuted(), false);
		if (opts.helpText() != null && !opts.helpText().isEmpty()) {
			g.text(font, opts.helpText(), x + w - font.width(opts.helpText()) - 6, y + h - 11, 0x8894A3B8, false);
		}
	}

	private void renderGizmo(GuiGraphicsExtractor g, Matrix3x2f pose, ScreenRectangle scissor, ScreenRectangle bounds,
							 int cx, int cy, float zoom, double cosY, double sinY, double cosP, double sinP,
							 ModelPartData p, String tool, int mouseX, int mouseY) {
		double gx = p.x;
		double gy = p.y + ("BLOCK_DISPLAY".equalsIgnoreCase(p.type) ? Math.max(0.05, p.scaleY) * 0.5 : 0.0);
		double gz = p.z;
		double[] origin = project(cx, cy, zoom, cosY, sinY, cosP, sinP, gx, gy, gz);
		float ox = (float) origin[0];
		float oy = (float) origin[1];

		double handleLen = 0.85;
		String[] axes = {"X", "Y", "Z"};
		int[] colors = {0xFFFF4D4D, 0xFF4ADE80, 0xFF38BDF8};
		double[][] dirs = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};

		if ("ROTATE".equalsIgnoreCase(tool)) {
			double rad = 0.72;
			int segs = 24;
			for (int a = 0; a < 3; a++) {
				List<float[]> pts = new ArrayList<>(segs + 1);
				for (int s = 0; s <= segs; s++) {
					double ang = Math.PI * 2.0 * s / segs;
					double ca = Math.cos(ang) * rad;
					double sa = Math.sin(ang) * rad;
					double wx = gx + (a == 0 ? 0 : (a == 1 ? ca : ca));
					double wy = gy + (a == 0 ? ca : (a == 1 ? 0 : sa));
					double wz = gz + (a == 0 ? sa : (a == 1 ? sa : 0));
					double[] pt = project(cx, cy, zoom, cosY, sinY, cosP, sinP, wx, wy, wz);
					pts.add(new float[]{(float) pt[0], (float) pt[1]});
				}
				// Approximate screen tangent for drag feel
				double[] end = project(cx, cy, zoom, cosY, sinY, cosP, sinP, gx + dirs[a][0] * rad, gy + dirs[a][1] * rad, gz + dirs[a][2] * rad);
				float dx = (float) (end[0] - ox);
				float dy = (float) (end[1] - oy);
				float len = Math.max(1f, (float) Math.hypot(dx, dy));
				gizmoHandles.add(new GizmoHandle(axes[a], ox, oy, (float) end[0], (float) end[1], -dy / len, dx / len, len, pts));
			}
		} else {
			for (int a = 0; a < 3; a++) {
				double[] tip = project(cx, cy, zoom, cosY, sinY, cosP, sinP,
						gx + dirs[a][0] * handleLen, gy + dirs[a][1] * handleLen, gz + dirs[a][2] * handleLen);
				float tx = (float) tip[0];
				float ty = (float) tip[1];
				float dx = tx - ox;
				float dy = ty - oy;
				float len = Math.max(1f, (float) Math.hypot(dx, dy));
				gizmoHandles.add(new GizmoHandle(axes[a], ox, oy, tx, ty, dx / len, dy / len, (float) (len / handleLen), List.of()));
			}
		}

		// Update hover state
		hoveredGizmoAxis = hitTestGizmo(mouseX, mouseY);

		for (int a = 0; a < gizmoHandles.size(); a++) {
			GizmoHandle gh = gizmoHandles.get(a);
			boolean hi = gh.axis().equals(activeGizmoAxis) || (activeGizmoAxis == null && gh.axis().equals(hoveredGizmoAxis));
			int col = hi ? 0xFFFFE066 : colors[a];
			float thick = hi ? 2.4f : 1.6f;

			if ("ROTATE".equalsIgnoreCase(tool)) {
				List<float[]> pts = gh.ringPts();
				for (int s = 0; s < pts.size() - 1; s++) {
					drawThickLine(g, pose, scissor, bounds, pts.get(s)[0], pts.get(s)[1], pts.get(s + 1)[0], pts.get(s + 1)[1], col, thick);
				}
			} else {
				drawThickLine(g, pose, scissor, bounds, gh.sx0(), gh.sy0(), gh.sx1(), gh.sy1(), col, thick);
				if ("SCALE".equalsIgnoreCase(tool)) {
					int hs = hi ? 4 : 3;
					g.fill(Math.round(gh.sx1()) - hs, Math.round(gh.sy1()) - hs,
							Math.round(gh.sx1()) + hs, Math.round(gh.sy1()) + hs, col);
				} else {
					// Arrowhead cone/wings
					float bx = gh.sx1() - gh.ux() * 8f;
					float by = gh.sy1() - gh.uy() * 8f;
					float px = -gh.uy() * 3.8f;
					float py = gh.ux() * 3.8f;
					drawThickLine(g, pose, scissor, bounds, gh.sx1(), gh.sy1(), bx + px, by + py, col, thick);
					drawThickLine(g, pose, scissor, bounds, gh.sx1(), gh.sy1(), bx - px, by - py, col, thick);
				}
			}
		}
		// Center pivot dot
		g.fill(Math.round(ox) - 2, Math.round(oy) - 2, Math.round(ox) + 2, Math.round(oy) + 2, 0xFFFFFFFF);
	}

	public String hitTestGizmo(double mx, double my) {
		String best = null;
		double bestDist = 9.0;
		for (GizmoHandle gh : gizmoHandles) {
			if (!gh.ringPts().isEmpty()) {
				for (int i = 0; i < gh.ringPts().size() - 1; i++) {
					float[] a = gh.ringPts().get(i);
					float[] b = gh.ringPts().get(i + 1);
					double d = distToSegment(mx, my, a[0], a[1], b[0], b[1]);
					if (d < bestDist) {
						bestDist = d;
						best = gh.axis();
					}
				}
			} else {
				double d = distToSegment(mx, my, gh.sx0(), gh.sy0(), gh.sx1(), gh.sy1());
				if (d < bestDist) {
					bestDist = d;
					best = gh.axis();
				}
			}
		}
		return best;
	}

	public int hitTestPart(double mx, double my) {
		int bestPart = -1;
		double bestDepth = Double.MAX_VALUE;
		for (PartHitFace f : hitFaces) {
			if (pointInQuad(mx, my, f.sx(), f.sy()) && f.depth() < bestDepth) {
				bestDepth = f.depth();
				bestPart = f.partIndex();
			}
		}
		return bestPart;
	}

	public String applyGizmoDrag(ModelPartData part, String tool, String axis,
								 double dragX, double dragY, boolean shiftDown, double snap) {
		GizmoHandle gh = null;
		for (GizmoHandle h : gizmoHandles) {
			if (h.axis().equals(axis)) {
				gh = h;
				break;
			}
		}
		if (gh == null) return null;

		double projPx = dragX * gh.ux() + dragY * gh.uy();
		double fine = shiftDown ? 0.25 : 1.0;

		if ("ROTATE".equalsIgnoreCase(tool)) {
			double degDelta = projPx * 1.4 * fine;
			switch (axis) {
				case "X" -> {
					part.rotX = wrapDeg(part.rotX + degDelta);
					return String.format(Locale.US, "RotX: %.1f°", part.rotX);
				}
				case "Y" -> {
					part.rotY = wrapDeg(part.rotY + degDelta);
					return String.format(Locale.US, "RotY: %.1f°", part.rotY);
				}
				case "Z" -> {
					part.rotZ = wrapDeg(part.rotZ + degDelta);
					return String.format(Locale.US, "RotZ: %.1f°", part.rotZ);
				}
			}
		}

		double worldDelta = (projPx / Math.max(8.0, gh.pxPerUnit())) * fine;
		if ("SCALE".equalsIgnoreCase(tool)) {
			switch (axis) {
				case "X" -> {
					part.scaleX = Math.clamp(snapVal(part.scaleX + worldDelta, snap), 0.05, 4.0);
					return String.format(Locale.US, "SX: %.2f", part.scaleX);
				}
				case "Y" -> {
					part.scaleY = Math.clamp(snapVal(part.scaleY + worldDelta, snap), 0.05, 4.0);
					return String.format(Locale.US, "SY: %.2f", part.scaleY);
				}
				case "Z" -> {
					part.scaleZ = Math.clamp(snapVal(part.scaleZ + worldDelta, snap), 0.05, 4.0);
					return String.format(Locale.US, "SZ: %.2f", part.scaleZ);
				}
			}
		} else {
			switch (axis) {
				case "X" -> {
					part.x = Math.clamp(snapVal(part.x + worldDelta, snap), -4.0, 4.0);
					return String.format(Locale.US, "X: %.2f", part.x);
				}
				case "Y" -> {
					part.y = Math.clamp(snapVal(part.y + worldDelta, snap), -2.0, 5.0);
					return String.format(Locale.US, "Y: %.2f", part.y);
				}
				case "Z" -> {
					part.z = Math.clamp(snapVal(part.z + worldDelta, snap), -4.0, 4.0);
					return String.format(Locale.US, "Z: %.2f", part.z);
				}
			}
		}
		return null;
	}

	private static double snapVal(double v, double snap) {
		if (snap <= 0.0) return v;
		return Math.round(v / snap) * snap;
	}

	private static double wrapDeg(double d) {
		double r = d % 360.0;
		if (r > 180.0) r -= 360.0;
		if (r < -180.0) r += 360.0;
		return r;
	}

	private static final double[] IDENTITY_TRACK = {0, 0, 0, 0, 0, 0, 1};

	private static ModelPartData evalAnimatedPart(ModelPartData base, AnimationData anim, float tick) {
		if (anim.keyframes == null || anim.keyframes.isEmpty()) return base;

		KeyframeData wPrev = null, wNext = null;
		KeyframeData pPrev = null, pNext = null;
		boolean hasWhole = false;
		boolean hasPart = false;

		for (KeyframeData kf : anim.keyframes) {
			if (kf == null) continue;
			if ("*".equals(kf.partTarget)) {
				hasWhole = true;
				if (kf.tick <= tick) wPrev = kf;
				else if (wNext == null) wNext = kf;
			} else if (matchesPartTarget(kf.partTarget, base.id)) {
				hasPart = true;
				if (kf.tick <= tick) pPrev = kf;
				else if (pNext == null) pNext = kf;
			}
		}
		if (!hasWhole && !hasPart) return base;

		double[] whole = hasWhole ? evalTrack(wPrev, wNext, tick, false, anim.durationTicks) : IDENTITY_TRACK;
		double[] part = hasPart ? evalTrack(pPrev, pNext, tick, true, anim.durationTicks) : IDENTITY_TRACK;

		ModelPartData out = base.copy();
		out.id = base.id;
		out.name = base.name;
		out.scaleX = base.scaleX * part[6] * whole[6];
		out.scaleY = base.scaleY * part[6] * whole[6];
		out.scaleZ = base.scaleZ * part[6] * whole[6];

		Quaternionf wholeRot = new Quaternionf().rotateXYZ(
				(float) Math.toRadians(whole[3]),
				(float) Math.toRadians(whole[4]),
				(float) Math.toRadians(whole[5])
		);
		Vector3f pos = new Vector3f(
				(float) ((base.x + part[0]) * whole[6]),
				(float) ((base.y + part[1]) * whole[6]),
				(float) ((base.z + part[2]) * whole[6])
		).rotate(wholeRot);

		out.x = pos.x + whole[0];
		out.y = pos.y + whole[1];
		out.z = pos.z + whole[2];
		out.rotX = base.rotX + part[3] + whole[3];
		out.rotY = base.rotY + part[4] + whole[4];
		out.rotZ = base.rotZ + part[5] + whole[5];
		return out;
	}

	private static double[] evalTrack(KeyframeData prev, KeyframeData next, float tick,
									  boolean anchorIdentity, int durationTicks) {
		if (prev != null && next != null && next.tick > prev.tick) {
			double t = ease((tick - prev.tick) / (double) (next.tick - prev.tick), next.easing);
			return new double[]{
					prev.offsetX + (next.offsetX - prev.offsetX) * t,
					prev.offsetY + (next.offsetY - prev.offsetY) * t,
					prev.offsetZ + (next.offsetZ - prev.offsetZ) * t,
					prev.rotX + (next.rotX - prev.rotX) * t,
					prev.rotY + (next.rotY - prev.rotY) * t,
					prev.rotZ + (next.rotZ - prev.rotZ) * t,
					prev.scale + (next.scale - prev.scale) * t
			};
		}
		if (prev == null && next != null) {
			if (anchorIdentity && next.tick > 0) {
				double t = ease(tick / (double) next.tick, next.easing);
				return new double[]{
						next.offsetX * t, next.offsetY * t, next.offsetZ * t,
						next.rotX * t, next.rotY * t, next.rotZ * t,
						1.0 + (next.scale - 1.0) * t
				};
			}
			return new double[]{next.offsetX, next.offsetY, next.offsetZ, next.rotX, next.rotY, next.rotZ, next.scale};
		}
		if (prev != null) {
			if (anchorIdentity && durationTicks > prev.tick) {
				double t = ease((tick - prev.tick) / (double) (durationTicks - prev.tick), "SMOOTH_STEP");
				return new double[]{
						prev.offsetX * (1.0 - t), prev.offsetY * (1.0 - t), prev.offsetZ * (1.0 - t),
						prev.rotX * (1.0 - t), prev.rotY * (1.0 - t), prev.rotZ * (1.0 - t),
						prev.scale + (1.0 - prev.scale) * t
				};
			}
			return new double[]{prev.offsetX, prev.offsetY, prev.offsetZ, prev.rotX, prev.rotY, prev.rotZ, prev.scale};
		}
		return IDENTITY_TRACK;
	}

	private static int lerpRgb(int c0, int c1, float t) {
		int r0 = (c0 >> 16) & 0xFF, g0 = (c0 >> 8) & 0xFF, b0 = c0 & 0xFF;
		int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
		int r = Math.round(r0 + (r1 - r0) * t);
		int g = Math.round(g0 + (g1 - g0) * t);
		int b = Math.round(b0 + (b1 - b0) * t);
		return (r << 16) | (g << 8) | b;
	}

	private static int parseHexArgb(String hex, int fallback) {
		if (hex == null || hex.isBlank()) return fallback;
		String clean = hex.trim().replace("#", "");
		if (clean.length() != 6) return fallback;
		try {
			return 0xFF000000 | Integer.parseInt(clean, 16);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static boolean matchesPartTarget(String target, String partId) {
		if (target == null || target.isBlank() || partId == null) return false;
		if ("*".equals(target)) return true;
		if (partId.equalsIgnoreCase(target)) return true;
		if (target.endsWith("*")) {
			String prefix = target.substring(0, target.length() - 1).toLowerCase(Locale.ROOT);
			return partId.toLowerCase(Locale.ROOT).startsWith(prefix);
		}
		return false;
	}

	private static double ease(double t, String mode) {
		double c = Math.max(0.0, Math.min(1.0, t));
		if (mode == null) return c;
		return switch (mode.toUpperCase(Locale.ROOT)) {
			case "EASE_IN" -> c * c;
			case "EASE_OUT" -> 1.0 - (1.0 - c) * (1.0 - c);
			case "EASE_IN_OUT" -> c < 0.5 ? 2 * c * c : 1.0 - Math.pow(-2 * c + 2, 2) / 2.0;
			case "BOUNCE" -> {
				double n1 = 7.5625, d1 = 2.75;
				if (c < 1 / d1) yield n1 * c * c;
				else if (c < 2 / d1) { double x = c - 1.5 / d1; yield n1 * x * x + 0.75; }
				else if (c < 2.5 / d1) { double x = c - 2.25 / d1; yield n1 * x * x + 0.9375; }
				else { double x = c - 2.625 / d1; yield n1 * x * x + 0.984375; }
			}
			case "ELASTIC" -> (c == 0.0 || c == 1.0)
					? c
					: Math.pow(2.0, -10.0 * c) * Math.sin((c * 10.0 - 0.75) * (2.0 * Math.PI / 3.0)) + 1.0;
			case "BACK_OUT" -> 1.0 + 2.70158 * Math.pow(c - 1.0, 3) + 1.70158 * Math.pow(c - 1.0, 2);
			case "BACK_IN" -> 2.70158 * c * c * c - 1.70158 * c * c;
			case "SMOOTH_STEP" -> c * c * (3.0 - 2.0 * c);
			case "PULSE" -> Math.sin(c * Math.PI);
			default -> c;
		};
	}

	private static double[] project(int cx, int cy, float zoom,
									double cosY, double sinY, double cosP, double sinP,
									double x, double y, double z) {
		double rx = x * cosY - z * sinY;
		double rz = x * sinY + z * cosY;
		double ry = y * cosP - rz * sinP;
		double depth = y * sinP + rz * cosP + 4.8;
		double persp = zoom * (4.0 / Math.max(1.2, depth));
		return new double[]{cx + rx * persp, cy - ry * persp, depth, persp};
	}

	private static void drawLine3D(GuiGraphicsExtractor g, Matrix3x2f pose, ScreenRectangle scissor, ScreenRectangle bounds,
								   int cx, int cy, float zoom,
								   double cosY, double sinY, double cosP, double sinP,
								   double x0, double y0, double z0,
								   double x1, double y1, double z1, int color, float thickness) {
		double[] a = project(cx, cy, zoom, cosY, sinY, cosP, sinP, x0, y0, z0);
		double[] b = project(cx, cy, zoom, cosY, sinY, cosP, sinP, x1, y1, z1);
		drawThickLine(g, pose, scissor, bounds, (float) a[0], (float) a[1], (float) b[0], (float) b[1], color, thickness);
	}

	private static void drawCompassLine(GuiGraphicsExtractor g, Matrix3x2f pose, ScreenRectangle scissor, ScreenRectangle bounds,
										int cx, int cy, double cosY, double sinY, double cosP, double sinP,
										double x, double y, double z, int color) {
		double rx = x * cosY - z * sinY;
		double rz = x * sinY + z * cosY;
		double ry = y * cosP - rz * sinP;
		drawThickLine(g, pose, scissor, bounds, cx, cy, (float) (cx + rx * 14.0), (float) (cy - ry * 14.0), color, 1.5f);
	}

	private static void drawThickLine(GuiGraphicsExtractor g, Matrix3x2f pose, ScreenRectangle scissor, ScreenRectangle bounds,
									  float x0, float y0, float x1, float y1, int color, float thickness) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float len = (float) Math.hypot(dx, dy);
		if (len < 0.01f) return;
		float nx = (-dy / len) * (thickness * 0.5f);
		float ny = (dx / len) * (thickness * 0.5f);
		g.guiRenderState.addGuiElement(new ColoredQuadState(
				RenderPipelines.GUI, TextureSetup.noTexture(), pose,
				x0 - nx, y0 - ny,
				x0 + nx, y0 + ny,
				x1 + nx, y1 + ny,
				x1 - nx, y1 - ny,
				color, scissor, bounds
		));
	}

	private static ScreenRectangle computeBounds(int x, int y, int w, int h, Matrix3x2f pose, ScreenRectangle scissor) {
		ScreenRectangle b = new ScreenRectangle(x, y, w, h).transformMaxBounds(pose);
		return scissor != null ? b.intersection(scissor) : b;
	}

	private static TextureAtlasSprite resolveBlockSprite(String rawMat) {
		if (rawMat == null || rawMat.isBlank()) return null;
		String clean = rawMat.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
		if (SPRITE_CACHE.containsKey(clean)) return SPRITE_CACHE.get(clean);
		try {
			Identifier id = Identifier.tryBuild("minecraft", clean);
			if (id == null) {
				SPRITE_CACHE.put(clean, null);
				return null;
			}
			Block block = BuiltInRegistries.BLOCK.getValue(id);
			if (block == Blocks.AIR) {
				SPRITE_CACHE.put(clean, null);
				return null;
			}
			TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager()
					.getBlockStateModelSet()
					.getParticleMaterial(block.defaultBlockState())
					.sprite();
			SPRITE_CACHE.put(clean, sprite);
			return sprite;
		} catch (Throwable t) {
			return null;
		}
	}

	private static ItemStack resolveItemStack(String rawMat) {
		if (rawMat == null || rawMat.isBlank()) return ItemStack.EMPTY;
		String clean = rawMat.trim().toLowerCase(Locale.ROOT).replace("minecraft:", "");
		if (ITEM_CACHE.containsKey(clean)) return ITEM_CACHE.get(clean);
		try {
			Identifier id = Identifier.tryBuild("minecraft", clean);
			if (id == null) return ItemStack.EMPTY;
			Item item = BuiltInRegistries.ITEM.getValue(id);
			ItemStack stack = new ItemStack(item);
			ITEM_CACHE.put(clean, stack);
			return stack;
		} catch (Throwable t) {
			return ItemStack.EMPTY;
		}
	}

	private static int shadeColor(int argb, float shade) {
		int a = (argb >>> 24) & 0xFF;
		int r = Math.clamp(Math.round(((argb >>> 16) & 0xFF) * shade), 0, 255);
		int g = Math.clamp(Math.round(((argb >>> 8) & 0xFF) * shade), 0, 255);
		int b = Math.clamp(Math.round((argb & 0xFF) * shade), 0, 255);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int parsePartColor(ModelPartData p, int fallback) {
		if (p.glowing && p.glowColorHex != null) {
			String clean = p.glowColorHex.replace("#", "").trim();
			if (clean.length() == 6) {
				try {
					return 0xFF000000 | Integer.parseInt(clean, 16);
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return fallback;
	}

	private static int parseBlockTint(String mat, ModelPartData p) {
		if (p.glowing) return parsePartColor(p, 0xFFFFD166);
		if (mat == null) return 0xFFB8C2D4;
		String m = mat.toUpperCase(Locale.ROOT);
		if (m.contains("GOLD")) return 0xFFEAB308;
		if (m.contains("DIAMOND") || m.contains("LIGHT_BLUE") || m.contains("ICE")) return 0xFF38BDF8;
		if (m.contains("AMETHYST") || m.contains("PURPUR") || m.contains("PURPLE") || m.contains("MAGENTA")) return 0xFFC084FC;
		if (m.contains("EMERALD") || m.contains("MOSS") || m.contains("AZALEA")) return 0xFF4ADE80;
		if (m.contains("RED") || m.contains("MAGMA")) return 0xFFEF4444;
		if (m.contains("QUARTZ") || m.contains("SNOW") || m.contains("CALCITE") || m.contains("WHITE")) return 0xFFE5E7EB;
		if (m.contains("OBSIDIAN") || m.contains("BLACKSTONE") || m.contains("DEEPSLATE")) return 0xFF334155;
		if (m.contains("COPPER")) return 0xFFD97706;
		return 0xFFA1A1AA;
	}

	private static boolean pointInQuad(double px, double py, float[] sx, float[] sy) {
		boolean pos = false, neg = false;
		for (int i = 0; i < 4; i++) {
			int j = (i + 1) % 4;
			double cross = (sx[j] - sx[i]) * (py - sy[i]) - (sy[j] - sy[i]) * (px - sx[i]);
			if (cross > 0) pos = true;
			if (cross < 0) neg = true;
			if (pos && neg) return false;
		}
		return true;
	}

	private static double distToSegment(double px, double py, double x0, double y0, double x1, double y1) {
		double dx = x1 - x0;
		double dy = y1 - y0;
		double lenSq = dx * dx + dy * dy;
		if (lenSq < 1e-6) return Math.hypot(px - x0, py - y0);
		double t = Math.clamp(((px - x0) * dx + (py - y0) * dy) / lenSq, 0.0, 1.0);
		return Math.hypot(px - (x0 + t * dx), py - (y0 + t * dy));
	}
}
