package com.example.scuffleclient.client.mixin;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.example.scuffleclient.client.ui.ScufflePauseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public class PauseScreenMixin {
	@Shadow
	@Final
	private boolean showPauseMenu;

	@Inject(method = "init", at = @At("HEAD"), cancellable = true)
	private void scuffleclient$replacePauseScreen(CallbackInfo ci) {
		if (this.showPauseMenu && ScuffleConfig.get().inGameCustomMenu) {
			ci.cancel();
			Minecraft.getInstance().gui.setScreen(new ScufflePauseScreen(true));
		}
	}
}
