package com.example.scuffleclient.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftTitleMixin {
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
	private void scuffleclient$customWindowTitle(CallbackInfoReturnable<String> cir) {
		String original = cir.getReturnValue();
		if (original != null) {
			cir.setReturnValue(
				original
					.replace("Minecraft*", "Scuffle Client")
					.replace("Minecraft", "Scuffle Client")
			);
		} else {
			cir.setReturnValue("Scuffle Client");
		}
	}
}
