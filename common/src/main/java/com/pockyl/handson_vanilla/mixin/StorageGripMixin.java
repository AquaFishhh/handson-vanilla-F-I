package com.pockyl.handson_vanilla.mixin;

import com.pockyl.diegesis.impl.client.hands.Hands;
import com.pockyl.diegesis.impl.client.hands.HandsSession;
import com.pockyl.handson_vanilla.client.hands.StorageStations;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HandsSession.class, remap = false)
abstract class StorageGripMixin {
    @Shadow @Final private static boolean[] WAS_CLOSED;

    @Inject(method = "reaches", at = @At("HEAD"), cancellable = true, require = 1)
    private static void handson_vanilla$containerWithinReach(InteractionHand side, CallbackInfoReturnable<Boolean> result) {
        if (StorageStations.wantsGrip(side)) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "isBusy", at = @At("HEAD"), cancellable = true, require = 1)
    private static void handson_vanilla$holdContainer(InteractionHand side, CallbackInfoReturnable<Boolean> result) {
        if (StorageStations.ownsGrip(side)) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private static void handson_vanilla$moveLids(CallbackInfo ci) {
        StorageStations.tick();
    }

    @Inject(method = "grips", at = @At("HEAD"), require = 1)
    private static void handson_vanilla$reserveLidGrip(LocalPlayer player, CallbackInfo ci) {
        for (InteractionHand side : InteractionHand.values()) {
            if (StorageStations.ownsGrip(side)) {
                WAS_CLOSED[side.ordinal()] = Hands.isClosed(side);
            }
        }
    }
}
