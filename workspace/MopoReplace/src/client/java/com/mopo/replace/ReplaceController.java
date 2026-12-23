package com.mopo.replace;

import com.mopo.replace.config.ReplaceConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ReplaceController {
	private static final ReplaceController INSTANCE = new ReplaceController();
	private static final double MAX_JOB_DISTANCE_SQR = 7.0 * 7.0;
	private static final int MAX_JOB_TICKS = 240;

	private static final Property<?>[] ORIENTATION_PROPERTIES = new Property<?>[]{
			BlockStateProperties.HORIZONTAL_FACING,
			BlockStateProperties.FACING,
			BlockStateProperties.AXIS,
			BlockStateProperties.HALF,
			BlockStateProperties.SLAB_TYPE,
			BlockStateProperties.STAIRS_SHAPE,
			BlockStateProperties.OPEN,
			BlockStateProperties.DOOR_HINGE
	};

	private boolean isInternalUse = false;
	private boolean useConsumedWhileHeld = false;
	private long tickCounter = 0L;
	private long lastHandledTick = -1L;
	private BlockPos lastReplacedPos = null;
	private int lastReplacedCooldown = 0;
	private ActiveReplaceJob activeJob = null;

	public record ResolvedTarget(
			BlockPos pos,
			BlockHitResult hit,
			InteractionHand hand,
			ItemStack stack,
			Block heldBlock,
			BlockState targetState,
			BlockState previewState
	) {
	}

	private static final class ActiveReplaceJob {
		final BlockPos pos;
		final BlockHitResult originalHit;
		final Direction hitFace;
		final InteractionHand hand;
		final Block heldBlock;
		final BlockState targetState;
		final BlockState previewState;
		boolean broken;
		int waitTicksRemaining;
		int elapsedTicks;

		ActiveReplaceJob(
				BlockPos pos,
				BlockHitResult originalHit,
				InteractionHand hand,
				Block heldBlock,
				BlockState targetState,
				BlockState previewState,
				boolean broken,
				int waitTicksRemaining
		) {
			this.pos = pos.immutable();
			this.originalHit = originalHit;
			this.hitFace = originalHit.getDirection();
			this.hand = hand;
			this.heldBlock = heldBlock;
			this.targetState = targetState;
			this.previewState = previewState;
			this.broken = broken;
			this.waitTicksRemaining = Math.max(0, waitTicksRemaining);
			this.elapsedTicks = 0;
		}
	}

	private ReplaceController() {
	}

	public static ReplaceController get() {
		return INSTANCE;
	}

	public void toggleEnabled(Minecraft mc) {
		setEnabled(mc, !ReplaceConfig.get().enabled);
	}

	public void setEnabled(Minecraft mc, boolean enabled) {
		ReplaceConfig cfg = ReplaceConfig.get();
		cfg.enabled = enabled;
		cfg.save();
		if (!enabled) {
			cancelActiveJob(mc);
		}
		if (cfg.showActionBarFeedback && mc != null && mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal(
					enabled ? "§aReplace Mode: ON" : "§7Replace Mode: OFF"
			));
		}
	}

	public void reset() {
		activeJob = null;
		lastReplacedPos = null;
		lastReplacedCooldown = 0;
		isInternalUse = false;
		useConsumedWhileHeld = false;
		lastHandledTick = -1L;
	}

	private void cancelActiveJob(Minecraft mc) {
		if (activeJob != null) {
			if (!activeJob.broken && mc != null && mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
			activeJob = null;
		}
	}

	public ResolvedTarget getActiveJobPreview() {
		ActiveReplaceJob job = activeJob;
		if (job == null) return null;
		return new ResolvedTarget(
				job.pos,
				job.originalHit,
				job.hand,
				ItemStack.EMPTY,
				job.heldBlock,
				job.targetState,
				job.previewState
		);
	}

	public ResolvedTarget resolveTarget(Minecraft mc) {
		ReplaceConfig cfg = ReplaceConfig.get();
		if (!cfg.enabled || mc == null || mc.player == null || mc.level == null || mc.gameMode == null) {
			return null;
		}
		if (mc.player.isSpectator()) {
			return null;
		}
		if (!(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
			return null;
		}

		InteractionHand hand = findReplacementHand(mc.player, cfg.allowOffhandBlock);
		if (hand == null) {
			return null;
		}
		ItemStack stack = mc.player.getItemInHand(hand);
		if (!(stack.getItem() instanceof BlockItem blockItem)) {
			return null;
		}

		Block heldBlock = blockItem.getBlock();
		BlockPos pos = bhr.getBlockPos();
		BlockState targetState = mc.level.getBlockState(pos);

		if (targetState.isAir() || targetState.canBeReplaced()) {
			return null;
		}
		if (!mc.player.isCreative() && targetState.getDestroySpeed(mc.level, pos) < 0.0f) {
			return null;
		}
		if (cfg.protectBlockEntities && targetState.hasBlockEntity()) {
			return null;
		}
		if (cfg.skipIdenticalBlock && targetState.getBlock() == heldBlock) {
			return null;
		}

		BlockState previewState = computePreviewState(mc, hand, stack, heldBlock, bhr, pos, targetState, cfg.matchBlockOrientation);
		return new ResolvedTarget(pos, bhr, hand, stack, heldBlock, targetState, previewState);
	}

	private static InteractionHand findReplacementHand(Player player, boolean allowOffhand) {
		if (player.getMainHandItem().getItem() instanceof BlockItem) {
			return InteractionHand.MAIN_HAND;
		}
		if (allowOffhand && player.getOffhandItem().getItem() instanceof BlockItem) {
			return InteractionHand.OFF_HAND;
		}
		return null;
	}

	private static BlockState computePreviewState(
			Minecraft mc,
			InteractionHand hand,
			ItemStack stack,
			Block heldBlock,
			BlockHitResult bhr,
			BlockPos pos,
			BlockState targetState,
			boolean matchOrientation
	) {
		BlockState state = null;
		try {
			BlockPlaceContext base = new BlockPlaceContext(mc.player, hand, stack, bhr);
			BlockPlaceContext ctx = BlockPlaceContext.at(base, pos, bhr.getDirection());
			state = heldBlock.getStateForPlacement(ctx);
		} catch (Exception ignored) {
		}
		if (state == null) {
			state = heldBlock.defaultBlockState();
		}
		if (matchOrientation) {
			for (Property<?> prop : ORIENTATION_PROPERTIES) {
				state = copyPropertyIfPresent(targetState, state, prop);
			}
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState copyPropertyIfPresent(BlockState from, BlockState to, Property<T> prop) {
		if (from.hasProperty(prop) && to.hasProperty(prop)) {
			T value = from.getValue(prop);
			if (prop.getPossibleValues().contains(value)) {
				return to.setValue(prop, value);
			}
		}
		return to;
	}

	public InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult bhr) {
		if (!level.isClientSide() || isInternalUse) {
			return InteractionResult.PASS;
		}
		ReplaceConfig cfg = ReplaceConfig.get();
		if (!cfg.enabled) {
			return InteractionResult.PASS;
		}

		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || mc.gameMode == null) {
			return InteractionResult.PASS;
		}

		if (!cfg.continuousReplace && useConsumedWhileHeld) {
			return InteractionResult.CONSUME;
		}

		BlockPos pos = bhr.getBlockPos();
		if (lastReplacedPos != null && lastReplacedPos.equals(pos) && lastReplacedCooldown > 0) {
			return InteractionResult.CONSUME;
		}
		if (activeJob != null && activeJob.pos.equals(pos)) {
			return InteractionResult.CONSUME;
		}

		if (lastHandledTick == tickCounter) {
			return InteractionResult.PASS;
		}

		ResolvedTarget target = resolveTarget(mc);
		if (target == null || !target.pos().equals(pos)) {
			return InteractionResult.PASS;
		}
		if (hand != target.hand()) {
			return InteractionResult.PASS;
		}

		lastHandledTick = tickCounter;
		if (!cfg.continuousReplace) {
			useConsumedWhileHeld = true;
		}

		boolean instantBreak = mc.player.isCreative()
				|| target.targetState().getDestroyProgress(mc.player, mc.level, pos) >= 1.0f;

		if (instantBreak) {
			mc.gameMode.startDestroyBlock(pos, bhr.getDirection());
			mc.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
			if (cfg.placeDelayTicks <= 0) {
				performPlace(mc, pos, bhr, target.hand());
				lastReplacedPos = pos.immutable();
				lastReplacedCooldown = Math.max(1, cfg.replaceCooldownTicks);
			} else {
				activeJob = new ActiveReplaceJob(
						pos, bhr, target.hand(), target.heldBlock(),
						target.targetState(), target.previewState(),
						true, cfg.placeDelayTicks
				);
			}
			return InteractionResult.CONSUME;
		}

		if (!cfg.survivalAutoMine) {
			return InteractionResult.PASS;
		}

		cancelActiveJob(mc);
		mc.gameMode.startDestroyBlock(pos, bhr.getDirection());
		mc.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		activeJob = new ActiveReplaceJob(
				pos, bhr, target.hand(), target.heldBlock(),
				target.targetState(), target.previewState(),
				false, cfg.placeDelayTicks
		);
		return InteractionResult.CONSUME;
	}

	public void onClientTick(Minecraft mc) {
		tickCounter++;

		if (mc != null && !mc.options.keyUse.isDown()) {
			useConsumedWhileHeld = false;
		}

		if (lastReplacedCooldown > 0) {
			lastReplacedCooldown--;
			if (lastReplacedCooldown == 0) {
				lastReplacedPos = null;
			}
		}

		ActiveReplaceJob job = activeJob;
		if (job == null) {
			return;
		}

		ReplaceConfig cfg = ReplaceConfig.get();
		if (mc == null || mc.player == null || mc.level == null || mc.gameMode == null
				|| !cfg.enabled || mc.gui.screen() != null) {
			cancelActiveJob(mc);
			return;
		}

		job.elapsedTicks++;
		if (job.elapsedTicks > MAX_JOB_TICKS) {
			cancelActiveJob(mc);
			return;
		}

		Vec3 center = Vec3.atCenterOf(job.pos);
		if (mc.player.getEyePosition().distanceToSqr(center) > MAX_JOB_DISTANCE_SQR) {
			cancelActiveJob(mc);
			return;
		}

		ItemStack currentStack = mc.player.getItemInHand(job.hand);
		if (!(currentStack.getItem() instanceof BlockItem bi) || bi.getBlock() != job.heldBlock) {
			cancelActiveJob(mc);
			return;
		}

		BlockState currentState = mc.level.getBlockState(job.pos);
		if (!job.broken) {
			if (currentState.isAir() || currentState.canBeReplaced()) {
				job.broken = true;
			} else {
				mc.gameMode.continueDestroyBlock(job.pos, job.hitFace);
				mc.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
				// Re-check immediately after continueDestroyBlock
				BlockState after = mc.level.getBlockState(job.pos);
				if (after.isAir() || after.canBeReplaced()) {
					job.broken = true;
				}
			}
		}

		if (job.broken) {
			if (job.waitTicksRemaining > 0) {
				job.waitTicksRemaining--;
				return;
			}
			performPlace(mc, job.pos, job.originalHit, job.hand);
			lastReplacedPos = job.pos.immutable();
			lastReplacedCooldown = Math.max(1, cfg.replaceCooldownTicks);
			activeJob = null;
		}
	}

	private void performPlace(Minecraft mc, BlockPos pos, BlockHitResult originalHit, InteractionHand hand) {
		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			return;
		}
		BlockState current = mc.level.getBlockState(pos);
		if (!current.isAir() && !current.canBeReplaced()) {
			return;
		}

		BlockHitResult placeHit = buildPlaceHitResult(mc.level, pos, originalHit);
		isInternalUse = true;
		try {
			InteractionResult res = mc.gameMode.useItemOn(mc.player, hand, placeHit);
			if (res.consumesAction()) {
				mc.player.swing(hand, SwingAnimation.DEFAULT, false);
			}
		} finally {
			isInternalUse = false;
		}
	}

	private static BlockHitResult buildPlaceHitResult(Level level, BlockPos targetPos, BlockHitResult originalHit) {
		Direction bestDir = null;
		BlockPos bestSupport = null;
		boolean bestIsPlain = false;

		for (Direction dir : Direction.values()) {
			BlockPos supportPos = targetPos.relative(dir);
			BlockState supportState = level.getBlockState(supportPos);
			if (supportState.isAir() || supportState.canBeReplaced()) {
				continue;
			}
			boolean plain = !supportState.hasBlockEntity();
			if (bestSupport == null || (plain && !bestIsPlain)) {
				bestDir = dir;
				bestSupport = supportPos;
				bestIsPlain = plain;
				if (plain) break;
			}
		}

		if (bestSupport != null && bestDir != null) {
			Direction placeFace = bestDir.getOpposite();
			double fracY = originalHit.getLocation().y - Math.floor(originalHit.getLocation().y);
			double hitX = targetPos.getX() + 0.5 + bestDir.getStepX() * 0.5;
			double hitY = bestDir.getAxis().isHorizontal()
					? targetPos.getY() + Math.max(0.05, Math.min(0.95, fracY))
					: targetPos.getY() + 0.5 + bestDir.getStepY() * 0.5;
			double hitZ = targetPos.getZ() + 0.5 + bestDir.getStepZ() * 0.5;
			return new BlockHitResult(new Vec3(hitX, hitY, hitZ), placeFace, bestSupport, false);
		}

		// Floating block fallback
		return new BlockHitResult(Vec3.atCenterOf(targetPos), originalHit.getDirection(), targetPos, false);
	}
}
