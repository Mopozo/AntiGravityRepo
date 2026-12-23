package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.head.HeadSkinModel;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class Head3DPreviewWidget extends AbstractWidget {
	private static final Identifier PREVIEW_TEX_ID = Identifier.fromNamespaceAndPath(MopoFabricLib.MOD_ID, "head_editor_preview");
	private static DynamicTexture previewTexture;
	private static Model.Simple headModel;
	private static long syncedRevision = -1L;
	private static boolean syncedShowHat = true;

	private final HeadSkinModel skinModel;
	private float rotX = -12.0f;
	private float rotY = 28.0f;
	private boolean showHat = true;
	private boolean autoSpin = false;
	private boolean dragging = false;

	public Head3DPreviewWidget(int x, int y, int width, int height, HeadSkinModel skinModel) {
		super(x, y, width, height, Component.literal("3D Head Preview"));
		this.skinModel = skinModel;
	}

	public boolean isShowHat() {
		return showHat;
	}

	public void setShowHat(boolean showHat) {
		this.showHat = showHat;
	}

	public boolean isAutoSpin() {
		return autoSpin;
	}

	public void setAutoSpin(boolean autoSpin) {
		this.autoSpin = autoSpin;
	}

	public void resetRotation() {
		this.rotX = -12.0f;
		this.rotY = 28.0f;
	}

	private static void ensureHeadModel() {
		if (headModel != null) return;
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		// Centered vertically at y=17.2px (1.075 blocks) so GuiSkinRenderer's -1.601 translate places cube dead-center
		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0)
						.addBox(-4.0F, 13.2F, -4.0F, 8.0F, 8.0F, 8.0F),
				PartPose.ZERO);
		root.addOrReplaceChild("hat",
				CubeListBuilder.create()
						.texOffs(32, 0)
						.addBox(-4.0F, 13.2F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.45F)),
				PartPose.ZERO);
		headModel = new Model.Simple(LayerDefinition.create(mesh, 64, 64).bakeRoot(), RenderTypes::entityTranslucent);
	}

	private static void ensureTextureSynced(Minecraft mc, HeadSkinModel model, boolean showHat) {
		if (previewTexture == null) {
			previewTexture = new DynamicTexture("mopo_head_editor_preview", 64, 64, true);
			mc.getTextureManager().register(PREVIEW_TEX_ID, previewTexture);
			syncedRevision = -1L;
		}
		if (syncedRevision != model.getRevision() || syncedShowHat != showHat) {
			try (NativeImage src = model.toNativeImage(!showHat)) {
				NativeImage dst = previewTexture.getPixels();
				if (dst != null) {
					for (int y = 0; y < 64; y++) {
						for (int x = 0; x < 64; x++) {
							dst.setPixel(x, y, src.getPixel(x, y));
						}
					}
					previewTexture.upload();
				}
			}
			syncedRevision = model.getRevision();
			syncedShowHat = showHat;
		}
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		g.fill(x, y, x + w, y + h, 0xDD0B0D14);
		StudioThemeRenderer.drawAccentOutline(g, x, y, w, h, 180);

		if (autoSpin && !dragging) {
			rotY = (rotY + 1.5f) % 360.0f;
		}

		ensureHeadModel();
		ensureTextureSynced(mc, skinModel, showHat);

		float poseScale = StudioViewport.poseScale(g);
		float scale = Math.min(w, h) * 0.92f * poseScale;
		float pivotY = -0.5f * (h * poseScale) / scale;
		int sx0 = StudioViewport.toScreenX(g, x + 2);
		int sy0 = StudioViewport.toScreenY(g, y + 2);
		int sx1 = StudioViewport.toScreenX(g, x + w - 2);
		int sy1 = StudioViewport.toScreenY(g, y + h - 2);
		g.skin(headModel, PREVIEW_TEX_ID, scale, rotX, rotY, pivotY, sx0, sy0, sx1, sy1);

		Font font = mc.font;
		g.centeredText(font, Component.literal("3D Head"), x + w / 2, y + h - 10, StudioThemeRenderer.textMuted());
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		dragging = true;
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (dragging) {
			rotX = Math.clamp(rotX - (float) dragY * 2.2f, -65.0f, 65.0f);
			rotY = (rotY + (float) dragX * 2.4f) % 360.0f;
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		dragging = false;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
