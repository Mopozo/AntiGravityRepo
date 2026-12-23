package com.example.scuffleclient.client.mixin;

import com.mojang.blaze3d.platform.IconSet;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.util.List;

@Mixin(IconSet.class)
public class IconSetMixin {
	@Inject(method = "getStandardIcons", at = @At("HEAD"), cancellable = true)
	private void scuffleclient$customWindowIcon(
		PackMetadataResources resources,
		CallbackInfoReturnable<List<IoSupplier<InputStream>>> cir
	) {
		if (IconSetMixin.class.getResource("/assets/scuffleclient/icon.png") != null) {
			IoSupplier<InputStream> icon = () ->
				IconSetMixin.class.getResourceAsStream("/assets/scuffleclient/icon.png");
			cir.setReturnValue(List.of(icon));
		}
	}
}
