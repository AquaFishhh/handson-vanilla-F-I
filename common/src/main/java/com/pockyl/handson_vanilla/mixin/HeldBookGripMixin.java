package com.pockyl.handson_vanilla.mixin;

import com.pockyl.diegesis.impl.client.hands.HandsSession;
import com.pockyl.handson_vanilla.client.HeldWrittenBook;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = HandsSession.class, remap = false)
abstract class HeldBookGripMixin {
    @Inject(method = "reaches", at = @At("HEAD"), cancellable = true)
    private static void handson_vanilla$pageInHand(InteractionHand hand, CallbackInfoReturnable<Boolean> result) {
        if (HeldWrittenBook.wantsGrip(hand)) {
            result.setReturnValue(true);
        }
    }
}
