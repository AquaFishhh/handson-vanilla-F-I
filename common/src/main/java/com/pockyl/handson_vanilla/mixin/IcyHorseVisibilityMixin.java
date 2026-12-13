package com.pockyl.handson_vanilla.mixin;

import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_vanilla.client.IcyHorses;

/**
 * Icy's Better Horses fades the horse its rider sits on while they look down in first person. At the mount station the camera
 * stands beside the horse, so the horse worked there stays whole. Without the mod nothing happens.
 */
@Pseudo
@Mixin(targets = "icy.betterhorses.net.client.render.BhMountedHorseVisibility", remap = false)
abstract class IcyHorseVisibilityMixin {
    @Inject(method = "getOpacity", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void handson_vanilla$whole(AbstractHorse horse, CallbackInfoReturnable<Float> cir) {
        if (IcyHorses.atStation(horse)) {
            cir.setReturnValue(1.0F);
        }
    }
}
