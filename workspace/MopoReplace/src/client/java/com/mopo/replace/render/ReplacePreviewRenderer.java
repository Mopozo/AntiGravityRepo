package com.mopo.replace.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.replace.ReplaceController;
import com.mopo.replace.config.ReplaceConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

public final class ReplacePreviewRenderer {
	private static final Direction[] ALL_DIRECTIONS_AND_NULL = new Direction[]{
			Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null
	};

	private ReplacePreviewRenderer() {
	}

	public static void onCollectSubmits(LevelRenderContext ctx) {
		if (ctx == null || ctx.levelState() == null || ctx.levelState().cameraRenderState == null) {
			return;
		}
		ReplaceConfig cfg = ReplaceConfig.get();
		if (!cfg.enabled || (!cfg.showGhostPreview && !cfg.showOutline)) {
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || mc.player == null || mc.gui.screen() != null) {
			return;
		}

		ReplaceController controller = ReplaceController.get();
		ReplaceController.ResolvedTarget target = controller.getActiveJobPreview();
		if (target == null) {
			target = controller.resolveTarget(mc);
		}
		if (target == null) {
			return;
		}

		CameraRenderState cam = ctx.levelState().cameraRenderState;
		Vec3 camPos = cam.pos;
		BlockPos pos = target.pos();
		BlockState previewState = target.previewState();

		boolean drewAnyQuad = false;

		if (cfg.showGhostPreview) {
			BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(previewState);
			List<BlockStateModelPart> parts = new ArrayList<>();
			model.collectParts(RandomSource.create(previewState.getSeed(pos)), parts);

			boolean hasQuads = false;
			for (BlockStateModelPart part : parts) {
				for (Direction dir : ALL_DIRECTIONS_AND_NULL) {
					if (!part.getQuads(dir).isEmpty()) {
						hasQuads = true;
						break;
					}
				}
				if (hasQuads) break;
			}

			if (hasQuads) {
				drewAnyQuad = true;
				final int alpha = clampInt((int) Math.round(cfg.previewOpacity * 255.0), 20, 245);
				final float brightness = (float) cfg.previewBrightness;
				final int light = cfg.fullBrightPreview
						? LightCoordsUtil.FULL_BRIGHT
						: LightCoordsUtil.getLightCoords(mc.level, pos);

				PoseStack poseStack = new PoseStack();
				poseStack.translate(pos.getX() - camPos.x, pos.getY() - camPos.y, pos.getZ() - camPos.z);
				poseStack.translate(0.5, 0.5, 0.5);
				poseStack.scale(1.004f, 1.004f, 1.004f);
				poseStack.translate(-0.5, -0.5, -0.5);

				ctx.submitNodeCollector().submitCustomGeometry(
						poseStack,
						RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS),
						(pose, consumer) -> {
							QuadInstance qi = new QuadInstance();
							qi.setLightCoords(light);
							qi.setOverlayCoords(OverlayTexture.NO_OVERLAY);

							for (BlockStateModelPart part : parts) {
								for (Direction dir : ALL_DIRECTIONS_AND_NULL) {
									List<BakedQuad> quads = part.getQuads(dir);
									for (BakedQuad quad : quads) {
										int rgb = 0xFFFFFF;
										if (quad.materialInfo().isTinted()) {
											BlockTintSource tint = mc.getBlockColors().getTintSource(previewState, quad.materialInfo().tintIndex());
											if (tint != null) {
												rgb = tint.colorInWorld(previewState, mc.level, pos) & 0xFFFFFF;
											}
										}
										float shade = faceShade(quad.direction());
										int argb = computeGhostColor(rgb, shade, brightness, alpha);
										qi.setColor(argb);
										consumer.putBakedQuad(pose, quad, qi);
									}
								}
							}
						}
				);
			}
		}

		if (cfg.showOutline || (cfg.showGhostPreview && !drewAnyQuad)) {
			AABB box = computeTargetBounds(mc, pos, previewState).inflate(0.005);
			DrawableGizmoPrimitives prims = new DrawableGizmoPrimitives();

			if (cfg.showGhostPreview && !drewAnyQuad) {
				int fillAlpha = clampInt((int) Math.round(cfg.previewOpacity * 110.0), 20, 140);
				int fillArgb = ARGB.color(fillAlpha, 235, 244, 255);
				addFilledBox(prims, box, fillArgb);
			}

			if (cfg.showOutline) {
				int outAlpha = clampInt((int) Math.round(cfg.outlineAlpha * 255.0), 25, 255);
				int outlineArgb = StudioThemeConfig.get().getAccentArgb(0.0f, outAlpha);
				addWireBox(prims, box, outlineArgb, 2.0f);
			}

			if (!prims.isEmpty()) {
				prims.submit(ctx.submitNodeCollector(), cam, false);
			}
		}
	}

	private static float faceShade(Direction dir) {
		if (dir == null) return 0.95f;
		return switch (dir) {
			case UP -> 1.0f;
			case NORTH, SOUTH -> 0.92f;
			case EAST, WEST -> 0.86f;
			case DOWN -> 0.78f;
		};
	}

	private static int computeGhostColor(int rgb, float shade, float brightness, int alpha) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;

		r = Math.round(r * shade);
		g = Math.round(g * shade);
		b = Math.round(b * shade);

		if (brightness > 1.0f) {
			float lighten = Math.min(1.0f, brightness - 1.0f);
			r = Math.round(r + (255 - r) * lighten);
			g = Math.round(g + (255 - g) * lighten);
			b = Math.round(b + (255 - b) * lighten);
		} else {
			r = Math.round(r * brightness);
			g = Math.round(g * brightness);
			b = Math.round(b * brightness);
		}

		return ARGB.color(alpha, clampInt(r, 0, 255), clampInt(g, 0, 255), clampInt(b, 0, 255));
	}

	private static AABB computeTargetBounds(Minecraft mc, BlockPos pos, BlockState state) {
		try {
			VoxelShape shape = state.getShape(mc.level, pos);
			if (!shape.isEmpty()) {
				return shape.bounds().move(pos);
			}
		} catch (Exception ignored) {
		}
		return new AABB(pos);
	}

	private static void addWireBox(DrawableGizmoPrimitives p, AABB b, int argb, float lineWidth) {
		Vec3 v000 = new Vec3(b.minX, b.minY, b.minZ);
		Vec3 v100 = new Vec3(b.maxX, b.minY, b.minZ);
		Vec3 v010 = new Vec3(b.minX, b.maxY, b.minZ);
		Vec3 v110 = new Vec3(b.maxX, b.maxY, b.minZ);
		Vec3 v001 = new Vec3(b.minX, b.minY, b.maxZ);
		Vec3 v101 = new Vec3(b.maxX, b.minY, b.maxZ);
		Vec3 v011 = new Vec3(b.minX, b.maxY, b.maxZ);
		Vec3 v111 = new Vec3(b.maxX, b.maxY, b.maxZ);

		// Bottom
		p.addLine(v000, v100, argb, lineWidth);
		p.addLine(v100, v101, argb, lineWidth);
		p.addLine(v101, v001, argb, lineWidth);
		p.addLine(v001, v000, argb, lineWidth);
		// Top
		p.addLine(v010, v110, argb, lineWidth);
		p.addLine(v110, v111, argb, lineWidth);
		p.addLine(v111, v011, argb, lineWidth);
		p.addLine(v011, v010, argb, lineWidth);
		// Verticals
		p.addLine(v000, v010, argb, lineWidth);
		p.addLine(v100, v110, argb, lineWidth);
		p.addLine(v101, v111, argb, lineWidth);
		p.addLine(v001, v011, argb, lineWidth);
	}

	private static void addFilledBox(DrawableGizmoPrimitives p, AABB b, int argb) {
		Vec3 v000 = new Vec3(b.minX, b.minY, b.minZ);
		Vec3 v100 = new Vec3(b.maxX, b.minY, b.minZ);
		Vec3 v010 = new Vec3(b.minX, b.maxY, b.minZ);
		Vec3 v110 = new Vec3(b.maxX, b.maxY, b.minZ);
		Vec3 v001 = new Vec3(b.minX, b.minY, b.maxZ);
		Vec3 v101 = new Vec3(b.maxX, b.minY, b.maxZ);
		Vec3 v011 = new Vec3(b.minX, b.maxY, b.maxZ);
		Vec3 v111 = new Vec3(b.maxX, b.maxY, b.maxZ);

		p.addQuad(v000, v100, v101, v001, argb); // bottom
		p.addQuad(v010, v011, v111, v110, argb); // top
		p.addQuad(v000, v010, v110, v100, argb); // north
		p.addQuad(v101, v111, v011, v001, argb); // south
		p.addQuad(v001, v011, v010, v000, argb); // west
		p.addQuad(v100, v110, v111, v101, argb); // east
	}

	private static int clampInt(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}
}
