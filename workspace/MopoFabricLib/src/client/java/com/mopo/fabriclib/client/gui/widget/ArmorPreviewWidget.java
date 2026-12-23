package com.mopo.fabriclib.client.gui.widget;

import com.mopo.fabriclib.MopoFabricLib;
import com.mopo.fabriclib.client.config.StudioThemeConfig;
import com.mopo.fabriclib.client.gui.StudioThemeRenderer;
import com.mopo.fabriclib.client.gui.StudioViewport;
import com.mopo.fabriclib.client.util.SafeItemRenderHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public class ArmorPreviewWidget extends AbstractWidget {
	public static final EquipmentSlot[] ARMOR_SLOTS = {
			EquipmentSlot.HEAD,
			EquipmentSlot.CHEST,
			EquipmentSlot.LEGS,
			EquipmentSlot.FEET
	};

	public static final EquipmentSlot[] GEAR_SLOTS = {
			EquipmentSlot.HEAD,
			EquipmentSlot.CHEST,
			EquipmentSlot.LEGS,
			EquipmentSlot.FEET,
			EquipmentSlot.MAINHAND,
			EquipmentSlot.OFFHAND
	};

	@FunctionalInterface
	public interface SlotContextListener {
		void onRightClickSlot(EquipmentSlot slot, double mouseX, double mouseY);
	}

	private final Function<EquipmentSlot, ItemStack> slotSupplier;
	private final Consumer<EquipmentSlot> onSelectSlot;
	private BiConsumer<EquipmentSlot, Boolean> onSelectSlotWithAlt;
	private SlotContextListener onRightClickSlot;
	private EquipmentSlot selectedSlot = EquipmentSlot.HEAD;
	private final Set<EquipmentSlot> targetSlots = EnumSet.noneOf(EquipmentSlot.class);

	private ClientMannequin mannequin;
	private ArmorStand armorStand;
	private boolean usePlayerModel = StudioThemeConfig.get().armorPreviewUsePlayer;
	private float yaw = 18.0f;
	private float pitch = 0.0f;
	private float zoomScale = 1.0f;
	private boolean autoSpin = false;
	private boolean draggingModel = false;
	private boolean renderErrorLogged = false;

	public ArmorPreviewWidget(int x, int y, int width, int height,
	                          Function<EquipmentSlot, ItemStack> slotSupplier,
	                          Consumer<EquipmentSlot> onSelectSlot) {
		super(x, y, width, height, Component.literal("Armor Preview"));
		this.slotSupplier = slotSupplier;
		this.onSelectSlot = onSelectSlot;
	}

	public EquipmentSlot getSelectedSlot() {
		return selectedSlot;
	}

	public void setSelectedSlot(EquipmentSlot slot) {
		if (slot != null) {
			this.selectedSlot = slot;
		}
	}

	public void setTargetSlots(Set<EquipmentSlot> slots) {
		this.targetSlots.clear();
		if (slots != null) {
			this.targetSlots.addAll(slots);
		}
	}

	public void setOnRightClickSlot(SlotContextListener listener) {
		this.onRightClickSlot = listener;
	}

	/**
	 * Optional slot-selection listener that also receives {@code true} when the Alt modifier is held
	 * (for Alt+Click multi-selection of armor/gear pieces).
	 */
	public void setOnSelectSlotWithAlt(BiConsumer<EquipmentSlot, Boolean> listener) {
		this.onSelectSlotWithAlt = listener;
	}

	public boolean isAutoSpin() {
		return autoSpin;
	}

	public void setAutoSpin(boolean autoSpin) {
		this.autoSpin = autoSpin;
	}

	public boolean isUsePlayerModel() {
		return usePlayerModel;
	}

	public void setUsePlayerModel(boolean usePlayerModel) {
		this.usePlayerModel = usePlayerModel;
	}

	public void resetPose() {
		this.yaw = 18.0f;
		this.pitch = 0.0f;
		this.zoomScale = 1.0f;
		this.autoSpin = false;
	}

	private record SlotRect(EquipmentSlot slot, int x, int y, int size, String emptyTag, String emptyHint) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + size && my >= y && my < y + size;
		}
	}

	private SlotRect[] computeSlotRects() {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		int slotSize = Math.clamp((h - 14) / 4, 14, 22);
		int slotGap = Math.clamp((h - 8 - slotSize * 4) / 3, 2, 10);
		int sx = x + 4;
		int sy0 = y + Math.max(3, (h - (slotSize * 4 + slotGap * 3)) / 2);

		int viewX1 = sx + slotSize + 4;
		int viewX2 = x + w - 3;
		int viewY2 = y + h - 3;
		int handSize = Math.clamp(Math.min((viewX2 - viewX1 - 10) / 2, slotSize), 14, 22);

		return new SlotRect[]{
				new SlotRect(EquipmentSlot.HEAD, sx, sy0, slotSize, "H", "Head Slot (Click: Select • Alt+Click: Multi-Select)"),
				new SlotRect(EquipmentSlot.CHEST, sx, sy0 + (slotSize + slotGap), slotSize, "C", "Chest Slot (Click: Select • Alt+Click: Multi-Select)"),
				new SlotRect(EquipmentSlot.LEGS, sx, sy0 + 2 * (slotSize + slotGap), slotSize, "L", "Legs Slot (Click: Select • Alt+Click: Multi-Select)"),
				new SlotRect(EquipmentSlot.FEET, sx, sy0 + 3 * (slotSize + slotGap), slotSize, "F", "Feet Slot (Click: Select • Alt+Click: Multi-Select)"),
				new SlotRect(EquipmentSlot.MAINHAND, viewX1 + 4, viewY2 - handSize - 4, handSize, "MH", "Mainhand Slot (Click: Select • Alt+Click: Multi-Select)"),
				new SlotRect(EquipmentSlot.OFFHAND, viewX2 - handSize - 4, viewY2 - handSize - 4, handSize, "OH", "Offhand Slot (Click: Select • Alt+Click: Multi-Select)")
		};
	}

	private LivingEntity ensurePreviewEntity(Minecraft mc) {
		if (mc.level == null) {
			mannequin = null;
			armorStand = null;
			return null;
		}
		LivingEntity activeEntity;
		if (usePlayerModel) {
			if (mannequin == null || mannequin.level() != mc.level) {
				mannequin = new ClientMannequin(mc.level, mc.playerSkinRenderCache());
				mannequin.setId(-999999);
			}
			activeEntity = mannequin;
		} else {
			if (armorStand == null || armorStand.level() != mc.level) {
				armorStand = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
				armorStand.setId(-999998);
			}
			armorStand.setShowArms(true);
			armorStand.setNoBasePlate(true);
			armorStand.setInvisible(false);
			activeEntity = armorStand;
		}
		activeEntity.setPose(Pose.STANDING);
		activeEntity.setShiftKeyDown(false);
		activeEntity.setOnGround(true);
		activeEntity.setNoGravity(true);
		activeEntity.setDeltaMovement(Vec3.ZERO);
		if (mc.player != null) {
			activeEntity.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ());
		}
		for (EquipmentSlot slot : GEAR_SLOTS) {
			ItemStack stack = slotSupplier.apply(slot);
			activeEntity.setItemSlot(slot, stack == null || stack.isEmpty() ? ItemStack.EMPTY : SafeItemRenderHelper.forDisplay(stack));
		}
		return activeEntity;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		g.fill(x, y, x + w, y + h, 0xDD0E1017);
		StudioThemeRenderer.drawAccentOutline(g, x, y, w, h, 175);

		SlotRect[] rects = computeSlotRects();
		int leftSlotSize = rects[0].size();
		int viewX1 = x + 4 + leftSlotSize + 4;
		int viewY1 = y + 3;
		int viewX2 = x + w - 3;
		int viewY2 = y + h - 3;
		int viewW = viewX2 - viewX1;
		int viewH = viewY2 - viewY1;

		g.fill(viewX1, viewY1, viewX2, viewY2, 0xAA0A0C12);
		g.outline(viewX1, viewY1, viewW, viewH, StudioThemeRenderer.borderSubtle());

		if (autoSpin && !draggingModel) {
			yaw = (yaw + 1.4f) % 360.0f;
		}

		LivingEntity previewEntity = ensurePreviewEntity(mc);
		if (previewEntity != null && viewW > 20 && viewH > 30) {
			try {
				EntityRenderState state = createPreviewState(mc.getEntityRenderDispatcher(), previewEntity);
				state.shadowPieces.clear();
				state.outlineColor = 0;

				if (state instanceof AvatarRenderState ars) {
					if (mc.player != null) {
						ars.skin = mc.player.getSkin();
					}
					ars.isSpectator = false;
					ars.fallFlyingTimeInTicks = 0.0f;
				}
				if (state instanceof ArmorStandRenderState asrs) {
					asrs.showArms = true;
					asrs.showBasePlate = false;
					asrs.isMarker = false;
					asrs.isSmall = false;
					asrs.wiggle = 10.0f;
					asrs.yRot = 180.0f + yaw;
				}
				if (state instanceof HumanoidRenderState hrs) {
					hrs.isCrouching = false;
					hrs.isFallFlying = false;
					hrs.isVisuallySwimming = false;
					hrs.isPassenger = false;
					hrs.swimAmount = 0.0f;
				}
				if (state instanceof LivingEntityRenderState lers) {
					lers.pose = Pose.STANDING;
					lers.walkAnimationPos = 0.0f;
					lers.walkAnimationSpeed = 0.0f;
					lers.isUpsideDown = false;
					lers.isInWater = false;
					lers.bodyRot = 180.0f + yaw;
					lers.yRot = 0.0f;
					lers.xRot = Math.clamp(pitch, -35.0f, 35.0f);
					if (lers.scale > 0.001f) {
						lers.boundingBoxWidth /= lers.scale;
						lers.boundingBoxHeight /= lers.scale;
					}
					lers.scale = 1.0f;
				}

				int baseScale = Math.max(20, Math.min(viewW / 2, (int) (viewH * 0.42f)));
				float poseScale = StudioViewport.poseScale(g);
				float renderScale = baseScale * zoomScale * poseScale;
				Quaternionf poseRot = new Quaternionf()
						.rotateZ((float) Math.PI)
						.mul(new Quaternionf().rotateX((float) Math.toRadians(Math.clamp(-pitch * 0.4f, -20.0f, 20.0f))));
				Quaternionf camRot = new Quaternionf();
				Vector3f offset = new Vector3f(0.0f, state.boundingBoxHeight / 2.0f + 0.0625f, 0.0f);

				int sx0 = StudioViewport.toScreenX(g, viewX1);
				int sy0 = StudioViewport.toScreenY(g, viewY1);
				int sx1 = StudioViewport.toScreenX(g, viewX2);
				int sy1 = StudioViewport.toScreenY(g, viewY2);
				g.entity(state, renderScale, offset, poseRot, camRot, sx0, sy0, sx1, sy1);
			} catch (Throwable t) {
				if (!renderErrorLogged) {
					renderErrorLogged = true;
					MopoFabricLib.LOGGER.warn("Failed to render 3D armor preview entity", t);
				}
				g.centeredText(font, Component.literal("3D Preview Error"), viewX1 + viewW / 2, viewY1 + viewH / 2 - 4, 0xFFFF6B7A);
			}
		}

		g.centeredText(font, Component.literal("Drag to Rotate"), viewX1 + viewW / 2, viewY1 + 4, StudioThemeRenderer.textMuted());

		// Render all 6 clickable gear slots (4 armor on left + Mainhand & Offhand in bottom viewport corners)
		ItemStack hoveredStack = ItemStack.EMPTY;
		String hoveredEmptyHint = null;
		for (SlotRect sr : rects) {
			boolean isSel = sr.slot() == selectedSlot;
			boolean isTarget = targetSlots.contains(sr.slot());
			boolean isHover = sr.contains(mouseX, mouseY);

			g.fill(sr.x(), sr.y(), sr.x() + sr.size(), sr.y() + sr.size(),
					isSel ? 0xEE222A3D : (isTarget ? 0xEE1B2638 : (isHover ? 0xEE1D2230 : 0xDD151822)));
			if (isSel) {
				StudioThemeRenderer.drawAccentOutline(g, sr.x(), sr.y(), sr.size(), sr.size(), 245);
			} else if (isTarget) {
				g.outline(sr.x(), sr.y(), sr.size(), sr.size(), StudioThemeConfig.get().getAccentArgb(0.3f, 210));
			} else {
				g.outline(sr.x(), sr.y(), sr.size(), sr.size(),
						isHover ? StudioThemeConfig.get().getAccentArgb(0.5f, 210) : StudioThemeRenderer.borderSubtle());
			}
			if (isTarget) {
				g.fill(sr.x() + 2, sr.y() + 2, sr.x() + 5, sr.y() + 5, StudioThemeConfig.get().getAccentArgb(0.6f, 255));
			}

			ItemStack piece = slotSupplier.apply(sr.slot());
			if (piece != null && !piece.isEmpty()) {
				ItemStack displayPiece = SafeItemRenderHelper.forDisplay(piece);
				if (sr.size() < 18) {
					float scale = Math.max(0.55f, (sr.size() - 2) / 16.0f);
					float off = (sr.size() - 16.0f * scale) * 0.5f;
					g.pose().pushMatrix();
					g.pose().translate(sr.x() + off, sr.y() + off);
					g.pose().scale(scale, scale);
					g.item(displayPiece, 0, 0);
					g.itemDecorations(font, displayPiece, 0, 0);
					g.pose().popMatrix();
				} else {
					int ix = sr.x() + (sr.size() - 16) / 2;
					int iy = sr.y() + (sr.size() - 16) / 2;
					g.item(displayPiece, ix, iy);
					g.itemDecorations(font, displayPiece, ix, iy);
				}
				if (isHover) {
					hoveredStack = displayPiece;
				}
			} else {
				int tw = font.width(sr.emptyTag());
				int maxW = Math.max(8, sr.size() - 4);
				if (tw > maxW) {
					float sc = Math.max(0.62f, maxW / (float) tw);
					g.pose().pushMatrix();
					g.pose().translate(sr.x() + sr.size() / 2.0f, sr.y() + (sr.size() - font.lineHeight * sc) / 2.0f + 0.5f);
					g.pose().scale(sc, sc);
					g.centeredText(font, Component.literal(sr.emptyTag()), 0, 0, StudioThemeRenderer.textMuted());
					g.pose().popMatrix();
				} else {
					g.centeredText(font, Component.literal(sr.emptyTag()), sr.x() + sr.size() / 2,
							sr.y() + (sr.size() - font.lineHeight) / 2 + 1, StudioThemeRenderer.textMuted());
				}
				if (isHover) {
					hoveredEmptyHint = sr.emptyHint();
				}
			}
		}

		if (!hoveredStack.isEmpty()) {
			g.setTooltipForNextFrame(font, hoveredStack, StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		} else if (hoveredEmptyHint != null) {
			g.setTooltipForNextFrame(font, Component.literal(hoveredEmptyHint), StudioViewport.toScreenX(g, mouseX), StudioViewport.toScreenY(g, mouseY));
		}
	}

	@SuppressWarnings("unchecked")
	private static <E extends Entity> EntityRenderState createPreviewState(EntityRenderDispatcher dispatcher, E entity) {
		EntityRenderer<? super E, EntityRenderState> renderer = (EntityRenderer<? super E, EntityRenderState>) dispatcher.getRenderer(entity);
		return renderer.createRenderState(entity, 1.0f);
	}

	@Override
	protected boolean isValidClickButton(MouseButtonInfo info) {
		return info.button() == InputConstants.MOUSE_BUTTON_LEFT || info.button() == InputConstants.MOUSE_BUTTON_RIGHT;
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		if (!active || !visible) return;
		double mx = event.x();
		double my = event.y();

		for (SlotRect sr : computeSlotRects()) {
			if (sr.contains(mx, my)) {
				selectedSlot = sr.slot();
				draggingModel = false;
				if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
					if (onRightClickSlot != null) {
						onRightClickSlot.onRightClickSlot(selectedSlot, mx, my);
					}
				} else if (onSelectSlotWithAlt != null) {
					onSelectSlotWithAlt.accept(selectedSlot, event.hasAltDown());
				} else if (onSelectSlot != null) {
					onSelectSlot.accept(selectedSlot);
				}
				return;
			}
		}

		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			draggingModel = true;
		}
	}

	@Override
	protected void onDrag(MouseButtonEvent event, double dragX, double dragY) {
		if (draggingModel) {
			yaw = (yaw - (float) dragX * 1.4f) % 360.0f;
			pitch = Math.clamp(pitch + (float) dragY * 0.8f, -40.0f, 40.0f);
		}
	}

	@Override
	public void onRelease(MouseButtonEvent event) {
		draggingModel = false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;
		zoomScale = Math.clamp(zoomScale + (float) scrollY * 0.1f, 0.55f, 1.75f);
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narration) {
		defaultButtonNarrationText(narration);
	}
}
