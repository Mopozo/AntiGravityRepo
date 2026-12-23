package com.example.scuffleclient.client.mixin;

import com.example.scuffleclient.client.config.ScuffleConfig;
import com.example.scuffleclient.client.ui.ScuffleTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public class TitleScreenMixin {
	@Inject(method = "init", at = @At("HEAD"), cancellable = true)
	private void scuffleclient$replaceTitleScreen(CallbackInfo ci) {
		if (ScuffleConfig.get().inGameCustomMenu) {
			ci.cancel();
			Minecraft.getInstance().gui.setScreen(new ScuffleTitleScreen());
		}
	}
}
